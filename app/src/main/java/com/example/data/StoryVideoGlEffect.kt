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
    private val sharpenAmount: Float // 0f .. 0.6f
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

            // 1. If 60fps interpolation is enabled and we have a previous frame with >=22ms gap (< ~45fps),
            //    render an intermediate motion-adaptive blended frame at the midpoint timestamp.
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

            // 2. Render current frame (with HD sharpen if configured)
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

            // 3. Save unmodified copy of current input frame for next midpoint interpolation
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

            vec3 sampleBlended(vec2 uv) {
                vec3 curr = texture2D(uCurrTex, uv).rgb;
                if (uBlendWeight <= 0.001) {
                    return curr;
                }
                vec3 prev = texture2D(uPrevTex, uv).rgb;

                // Adaptive motion-weighted blend: smooth on pans/slow motion,
                // avoids harsh ghosting on sudden high-delta jumps.
                float diff = length(curr - prev) / 1.73205;
                float adaptiveWeight = uBlendWeight * mix(1.0, 0.72, smoothstep(0.18, 0.65, diff));
                return mix(curr, prev, adaptiveWeight);
            }

            void main() {
                vec3 center = sampleBlended(vTexSamplingCoord);
                if (uSharpen <= 0.005) {
                    gl_FragColor = vec4(center, 1.0);
                    return;
                }

                vec3 up = sampleBlended(vTexSamplingCoord + vec2(0.0, uTexelSize.y));
                vec3 down = sampleBlended(vTexSamplingCoord - vec2(0.0, uTexelSize.y));
                vec3 left = sampleBlended(vTexSamplingCoord - vec2(uTexelSize.x, 0.0));
                vec3 right = sampleBlended(vTexSamplingCoord + vec2(uTexelSize.x, 0.0));

                vec3 blur = (up + down + left + right) * 0.25;
                vec3 detail = center - blur;
                vec3 sharpened = clamp(center + detail * (uSharpen * 1.4), 0.0, 1.0);
                gl_FragColor = vec4(sharpened, 1.0);
            }
        """
    }
}
