package com.ignis.app.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ignis.app.ui.body.Crop
import com.ignis.app.ui.body.SleekFemaleBody
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.IgnisVariant

/** Debug-only screen for the SleekFemaleBody screenshot check (levels copied from the exercise library). */
class SleekGalleryActivity : ComponentActivity() {
    private val samples = listOf(
        "Curl (biceps)" to mapOf("biceps_short" to 3, "biceps_long" to 3, "brachialis" to 2, "forearm_flexors" to 2),
        "Pulldown (lats)" to mapOf("lats" to 4, "upper_back" to 2, "rear_delts" to 1),
        "Calf raise (calves)" to mapOf("gastrocnemius" to 4, "soleus" to 3),
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            IgnisTheme(IgnisVariant.VIOLET) {
                Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
                    Text("SleekFemaleBody", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        samples.forEach { (label, levels) ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onBackground)
                                SleekFemaleBody(levels, Modifier.fillMaxSize().padding(top = 8.dp), Crop.FULL, animated = true)
                            }
                        }
                    }
                }
            }
        }
    }
}
