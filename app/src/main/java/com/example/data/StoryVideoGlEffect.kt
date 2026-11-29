package com.example.data

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.GlObjectsProvider
import androidx.media3.common.GlTextureInfo
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import java.util.ArrayDeque
import java.util.concurrent.Executor

@OptIn(UnstableApi::class)
class StoryVideoGlEffect(
    private val interpolateTo60Fps: Boolean,
    private val sharpenAmount: Float // 0f .. 0.7f
) : GlEffect {

    override fun toGlShaderProgram(
        context: Context,
        useHdr: Boolean
    ): GlShaderProgram {
        return StoryVideoGlShaderProgram(
            interpolateTo60Fps = interpolateTo60Fps,
            sharpenAmount = sharpenAmount
        )
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return !interpolateTo60Fps && sharpenAmount <= 0.01f
    }
}

@OptIn(UnstableApi::class)
private class StoryVideoGlShaderProgram(
    private val interpolateTo60Fps: Boolean,
    private val sharpenAmount: Float
) : GlShaderProgram {

    private var inputListener: GlShaderProgram.InputListener =
        object : GlShaderProgram.InputListener {}
    private var outputListener: GlShaderProgram.OutputListener =
        object : GlShaderProgram.OutputListener {}
    private var errorListener: GlShaderProgram.ErrorListener =
        GlShaderProgram.ErrorListener { }
    private var errorExecutor: Executor = Executor { it.run() }

    private var glProgram: GlProgram? = null
    private var configuredWidth = 0
    private var configuredHeight = 0

    private val availableOutputTextures = ArrayDeque<GlTextureInfo>()
    private val allOutputTextures = mutableListOf<GlTextureInfo>()
    private var prevFrameTexture: GlTextureInfo? = null
    private var hasPrevFrame = false
    private var prevPresentationTimeUs = 0L
    private var waitingForOutputTexture = false

    override fun setInputListener(inputListener: GlShaderProgram.InputListener) {
        this.inputListener = inputListener
        if (canAcceptInput()) {
            inputListener.onReadyToAcceptInputFrame()
        }
    }

    override fun setOutputListener(outputListener: GlShaderProgram.OutputListener) {
        this.outputListener = outputListener
    }

    override fun setErrorListener(
        errorListenerExecutor: Executor,
        errorListener: GlShaderProgram.ErrorListener
    ) {
        this.errorExecutor = errorListenerExecutor
        this.errorListener = errorListener
    }

    override fun queueInputFrame(
        glObjectsProvider: GlObjectsProvider,
        inputTexture: GlTextureInfo,
        presentationTimeUs: Long
    ) {
        try {
            ensureInitialized(glObjectsProvider, inputTexture.width, inputTexture.height)

            val program = glProgram ?: return
            val w = configuredWidth
            val h = configuredHeight

            // 1. Emit motion-compensated interpolated midpoint frame for <= ~45fps sources
            if (interpolateTo60Fps && hasPrevFrame) {
                val deltaUs = presentationTimeUs - prevPresentationTimeUs
                if (deltaUs in 22_000L..250_000L) {
                    val midTex = availableOutputTextures.pollFirst()
                    val prevTex = prevFrameTexture
                    if (midTex != null && prevTex != null) {
                        val midTimeUs = prevPresentationTimeUs + deltaUs / 2L
                        renderFrame(
                            program = program,
                            targetFboId = midTex.fboId,
                            width = w,
                            height = h,
                            currTexId = inputTexture.texId,
                            prevTexId = prevTex.texId,
                            blendWeight = 0.5f,
                            sharpen = sharpenAmount
                        )
                        outputListener.onOutputFrameAvailable(midTex, midTimeUs)
                    }
                }
            }

            // 2. Render current frame with Pro HD dual-radius sharpen + clarity + subtle vibrance
            val currOutTex = availableOutputTextures.pollFirst()
            if (currOutTex != null) {
                renderFrame(
                    program = program,
                    targetFboId = currOutTex.fboId,
                    width = w,
                    height = h,
                    currTexId = inputTexture.texId,
                    prevTexId = inputTexture.texId,
                    blendWeight = 0.0f,
                    sharpen = sharpenAmount
                )
                outputListener.onOutputFrameAvailable(currOutTex, presentationTimeUs)
            }

            // 3. Keep clean unmodified copy of current frame for next midpoint interpolation
            if (interpolateTo60Fps) {
                val prevTex = prevFrameTexture
                if (prevTex != null) {
                    renderFrame(
                        program = program,
                        targetFboId = prevTex.fboId,
                        width = w,
                        height = h,
                        currTexId = inputTexture.texId,
                        prevTexId = inputTexture.texId,
                        blendWeight = 0.0f,
                        sharpen = 0.0f
                    )
                    hasPrevFrame = true
                    prevPresentationTimeUs = presentationTimeUs
                }
            }

            inputListener.onInputFrameProcessed(inputTexture)

            if (canAcceptInput()) {
                waitingForOutputTexture = false
                inputListener.onReadyToAcceptInputFrame()
            } else {
                waitingForOutputTexture = true
            }
        } catch (e: Exception) {
            errorExecutor.execute {
                errorListener.onError(VideoFrameProcessingException.from(e, presentationTimeUs))
            }
        }
    }

    override fun releaseOutputFrame(outputTexture: GlTextureInfo) {
        availableOutputTextures.addLast(outputTexture)
        if (waitingForOutputTexture && canAcceptInput()) {
            waitingForOutputTexture = false
            inputListener.onReadyToAcceptInputFrame()
        }
    }

    override fun signalEndOfCurrentInputStream() {
        hasPrevFrame = false
        outputListener.onCurrentOutputStreamEnded()
    }

    override fun flush() {
        hasPrevFrame = false
        waitingForOutputTexture = false
        availableOutputTextures.clear()
        availableOutputTextures.addAll(allOutputTextures)
        inputListener.onFlush()
        if (canAcceptInput()) {
            inputListener.onReadyToAcceptInputFrame()
        }
    }

    override fun release() {
        try {
            glProgram?.delete()
            glProgram = null
            allOutputTextures.forEach { it.release() }
            allOutputTextures.clear()
            availableOutputTextures.clear()
            prevFrameTexture?.release()
            prevFrameTexture = null
            hasPrevFrame = false
        } catch (e: Exception) {
            errorExecutor.execute {
                errorListener.onError(VideoFrameProcessingException.from(e))
            }
        }
    }

    private fun canAcceptInput(): Boolean {
        val requiredFree = if (interpolateTo60Fps) 2 else 1
        return allOutputTextures.isEmpty() || availableOutputTextures.size >= requiredFree
    }

    private fun ensureInitialized(
        glObjectsProvider: GlObjectsProvider,
        width: Int,
        height: Int
    ) {
        if (glProgram == null) {
            val program = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            program.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            glProgram = program
        }

        if (configuredWidth != width || configuredHeight != height) {
            allOutputTextures.forEach { it.release() }
            allOutputTextures.clear()
            availableOutputTextures.clear()
            prevFrameTexture?.release()
            prevFrameTexture = null
            hasPrevFrame = false

            configuredWidth = width
            configuredHeight = height

            val poolSize = if (interpolateTo60Fps) 4 else 2
            repeat(poolSize) {
                val texId = GlUtil.createTexture(width, height, false)
                val info = glObjectsProvider.createBuffersForTexture(texId, width, height)
                allOutputTextures.add(info)
                availableOutputTextures.addLast(info)
            }

            if (interpolateTo60Fps) {
                val prevId = GlUtil.createTexture(width, height, false)
                prevFrameTexture = glObjectsProvider.createBuffersForTexture(prevId, width, height)
            }
        }
    }

    private fun renderFrame(
        program: GlProgram,
        targetFboId: Int,
        width: Int,
        height: Int,
        currTexId: Int,
        prevTexId: Int,
        blendWeight: Float,
        sharpen: Float
    ) {
        GlUtil.focusFramebufferUsingCurrentContext(targetFboId, width, height)
        GlUtil.clearFocusedBuffers()

        program.use()
        program.setSamplerTexIdUniform("uCurrTex", currTexId, 0)
        program.setSamplerTexIdUniform("uPrevTex", prevTexId, 1)
        program.setFloatUniform("uBlendWeight", blendWeight)
        program.setFloatUniform("uSharpen", sharpen)
        program.setFloatsUniform("uTexelSize", floatArrayOf(1f / width.toFloat(), 1f / height.toFloat()))
        program.bindAttributesAndUniforms()

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GlUtil.checkGlError()
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uCurrTex;
            uniform sampler2D uPrevTex;
            uniform float uBlendWeight;
            uniform float uSharpen;
            uniform vec2 uTexelSize;
            varying vec2 vTexSamplingCoord;

            vec3 sampleInterpolated(vec2 uv) {
                vec3 curr = texture2D(uCurrTex, uv).rgb;
                if (uBlendWeight <= 0.001) {
                    return curr;
                }
                vec3 prev = texture2D(uPrevTex, uv).rgb;
                float bestDiff = length(curr - prev);
                vec2 bestOffset = vec2(0.0);

                // 4-direction micro motion search (+/- 2.5 texels) to align moving edges
                vec2 stepX = vec2(uTexelSize.x * 2.5, 0.0);
                vec2 stepY = vec2(0.0, uTexelSize.y * 2.5);

                vec3 cR = texture2D(uCurrTex, uv + stepX).rgb;
                vec3 pR = texture2D(uPrevTex, uv - stepX).rgb;
                float dR = length(cR - pR);
                if (dR < bestDiff) { bestDiff = dR; bestOffset = stepX; }

                vec3 cL = texture2D(uCurrTex, uv - stepX).rgb;
                vec3 pL = texture2D(uPrevTex, uv + stepX).rgb;
                float dL = length(cL - pL);
                if (dL < bestDiff) { bestDiff = dL; bestOffset = -stepX; }

                vec3 cU = texture2D(uCurrTex, uv + stepY).rgb;
                vec3 pU = texture2D(uPrevTex, uv - stepY).rgb;
                float dU = length(cU - pU);
                if (dU < bestDiff) { bestDiff = dU; bestOffset = stepY; }

                vec3 cD = texture2D(uCurrTex, uv - stepY).rgb;
                vec3 pD = texture2D(uPrevTex, uv + stepY).rgb;
                float dD = length(cD - pD);
                if (dD < bestDiff) { bestDiff = dD; bestOffset = -stepY; }

                vec3 alignedCurr = texture2D(uCurrTex, uv + bestOffset * 0.5).rgb;
                vec3 alignedPrev = texture2D(uPrevTex, uv - bestOffset * 0.5).rgb;

                float normDiff = bestDiff / 1.73205;
                float w = uBlendWeight * mix(1.0, 0.65, smoothstep(0.15, 0.55, normDiff));
                return mix(alignedCurr, alignedPrev, w);
            }

            vec3 applyVibrance(vec3 col, float vibrance) {
                float maxC = max(col.r, max(col.g, col.b));
                float minC = min(col.r, min(col.g, col.b));
                float sat = maxC - minC;
                float lum = dot(col, vec3(0.299, 0.587, 0.114));
                float boost = vibrance * (1.0 - sat);
                return clamp(mix(vec3(lum), col, 1.0 + boost), 0.0, 1.0);
            }

            void main() {
                vec3 center = sampleInterpolated(vTexSamplingCoord);
                if (uSharpen <= 0.005) {
                    gl_FragColor = vec4(center, 1.0);
                    return;
                }

                // Dual-radius unsharp mask: 1px fine edge sharpen + 2.5px local clarity
                vec3 u1 = sampleInterpolated(vTexSamplingCoord + vec2(0.0, uTexelSize.y));
                vec3 d1 = sampleInterpolated(vTexSamplingCoord - vec2(0.0, uTexelSize.y));
                vec3 l1 = sampleInterpolated(vTexSamplingCoord - vec2(uTexelSize.x, 0.0));
                vec3 r1 = sampleInterpolated(vTexSamplingCoord + vec2(uTexelSize.x, 0.0));
                vec3 blurFine = (u1 + d1 + l1 + r1) * 0.25;

                vec2 diag = uTexelSize * 2.5;
                vec3 w1 = sampleInterpolated(vTexSamplingCoord + vec2(diag.x, diag.y));
                vec3 w2 = sampleInterpolated(vTexSamplingCoord + vec2(-diag.x, diag.y));
                vec3 w3 = sampleInterpolated(vTexSamplingCoord + vec2(diag.x, -diag.y));
                vec3 w4 = sampleInterpolated(vTexSamplingCoord + vec2(-diag.x, -diag.y));
                vec3 blurWide = (w1 + w2 + w3 + w4) * 0.25;

                vec3 fineDetail = center - blurFine;
                vec3 wideClarity = center - blurWide;

                vec3 enhanced = center + fineDetail * (uSharpen * 2.4) + wideClarity * (uSharpen * 0.65);
                enhanced = clamp(enhanced, 0.0, 1.0);
                enhanced = applyVibrance(enhanced, uSharpen * 0.28);

                gl_FragColor = vec4(enhanced, 1.0);
            }
        """
    }
}
