package io.github.unibluee.samsungkeyboardtweak

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.unibluee.samsungkeyboardtweak.data.LocaleHelper
import io.github.unibluee.samsungkeyboardtweak.ui.MainScreen
import io.github.unibluee.samsungkeyboardtweak.ui.theme.SamsungKeyboardTweakTheme

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SamsungKeyboardTweakTheme {
                MainScreen(
                    onLanguageSelected = { tag ->
                        LocaleHelper.setLanguageTag(this, tag)
                        recreate()
                    }
                )
            }
        }
    }
}
