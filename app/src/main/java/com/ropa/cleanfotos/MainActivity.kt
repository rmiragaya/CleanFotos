package com.ropa.cleanfotos

import android.Manifest.permission.*
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import com.ropa.cleanfotos.ui.CleanTheme
import com.ropa.cleanfotos.ui.ReviewApp

class MainActivity : ComponentActivity() {
    private val model by viewModels<ReviewViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        window.isNavigationBarContrastEnforced = false
        setContent { CleanTheme { Root(model) } }
    }

    @Composable
    private fun Root(model: ReviewViewModel) {
        val state by model.state.collectAsStateWithLifecycle()
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        var asked by rememberSaveable { mutableStateOf(false) }
        val permission = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
            asked = true
            // The permission activity normally returns before ON_RESUME.
            if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                model.resume(photoAccess())
            }
        }
        val consent = rememberLauncherForActivityResult(StartIntentSenderForResult()) { result ->
            model.consentResult(
                approved = result.resultCode == Activity.RESULT_OK,
                failedToLaunch = result.data?.hasExtra(StartIntentSenderForResult.EXTRA_SEND_INTENT_EXCEPTION) == true,
            )
        }

        LifecycleResumeEffect(model) {
            model.resume(photoAccess())
            onPauseOrDispose { }
        }
        LaunchedEffect(state.request, lifecycle) {
            val sender = state.request ?: return@LaunchedEffect
            lifecycle.withResumed {
                if (model.state.value.request === sender) {
                    model.consumeRequest()
                    try {
                        consent.launch(IntentSenderRequest.Builder(sender).build())
                    } catch (_: RuntimeException) {
                        model.consentResult(false, failedToLaunch = true)
                    }
                }
            }
        }

        ReviewApp(
            state, model, asked,
            requestAccess = { permission.launch(photoPermissions()) },
            openSettings = {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            },
            retry = { model.resume(photoAccess()) },
        )
    }
}

internal fun photoPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(READ_MEDIA_IMAGES, READ_MEDIA_VISUAL_USER_SELECTED)
    Build.VERSION.SDK_INT >= 33 -> arrayOf(READ_MEDIA_IMAGES)
    else -> arrayOf(READ_EXTERNAL_STORAGE)
}

internal fun Context.photoAccess(): Access = when {
    checkSelfPermission(photoPermissions().first()) == PackageManager.PERMISSION_GRANTED -> Access.ALL
    Build.VERSION.SDK_INT >= 34 &&
        checkSelfPermission(READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED -> Access.SELECTED
    else -> Access.NONE
}
