package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.WaBg
import com.example.ui.theme.WaBorder
import com.example.ui.theme.WaCard
import com.example.ui.theme.WaGreen
import com.example.ui.theme.WaMuted
import com.example.ui.theme.WaPanel

private data class WaTipItem(
    val number: Int,
    val title: String,
    val description: String
)

private val waTipsList = listOf(
    WaTipItem(
        number = 1,
        title = "Trik Kirim ke Chat Diri Sendiri (Opsi HD)",
        description = "Setelah menyimpan hasil dari aplikasi ini, buka WhatsApp lalu kirim foto atau video ke nomor Anda sendiri (Message Yourself) dengan menekan ikon HD di bagian atas. Setelah terkirim, tekan Teruskan (Forward) ke Status Saya."
    ),
    WaTipItem(
        number = 2,
        title = "Ubah Kualitas Upload Media di Pengaturan WA",
        description = "Buka Setelan WhatsApp -> Penyimpanan dan Data -> Kualitas unggahan media, lalu pilih Kualitas HD. Pastikan juga opsi \"Kurangi penggunaan data\" dalam keadaan mati saat mengunggah status."
    ),
    WaTipItem(
        number = 3,
        title = "Gunakan Rasio 9:16 & Hindari Zoom di WA",
        description = "Jangan melakukan pinch-to-zoom atau memotong foto langsung di dalam editor Status WA karena memicu re-encoding berulang. Gunakan fitur 9:16 Blur BG atau Full Crop di aplikasi ini agar pas layar HP."
    ),
    WaTipItem(
        number = 4,
        title = "Jangan Edit Ulang dengan Stiker/Teks Berlebih",
        description = "Menambahkan stiker animasi atau GIF di atas foto HD di WhatsApp sering kali mengubah foto statis menjadi video berbitrate rendah. Usahakan unggah media bersih tanpa stiker animasi untuk ketajaman maksimal."
    )
)

@Composable
fun TipsScreen(
    onBackToOptimizer: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 18.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        val isTwoColumn = maxWidth >= 720.dp

        Column(
            modifier = Modifier
                .widthIn(max = 880.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Hero Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(WaCard, WaPanel)
                        )
                    )
                    .border(1.dp, WaBorder, RoundedCornerShape(22.dp))
                    .padding(22.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = WaGreen.copy(alpha = 0.15f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = WaGreen,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.tips_badge),
                                color = WaGreen,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.tips_hero_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White
                    )

                    Text(
                        text = stringResource(R.string.tips_hero_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = WaMuted
                    )
                }
            }

            // Tips Grid / List
            if (isTwoColumn) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    waTipsList.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            pair.forEach { tip ->
                                TipCard(tip = tip, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    waTipsList.forEach { tip ->
                        TipCard(tip = tip, modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onBackToOptimizer,
                colors = ButtonDefaults.buttonColors(
                    containerColor = WaGreen,
                    contentColor = WaBg
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(50.dp)
                    .testTag("back_to_optimizer_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.tips_back_cta),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
private fun TipCard(
    tip: WaTipItem,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = WaCard,
        border = BorderStroke(1.dp, WaBorder)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(WaGreen.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = tip.number.toString(),
                    color = WaGreen,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            Text(
                text = tip.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )

            Text(
                text = tip.description,
                style = MaterialTheme.typography.bodyMedium,
                color = WaMuted
            )
        }
    }
}
