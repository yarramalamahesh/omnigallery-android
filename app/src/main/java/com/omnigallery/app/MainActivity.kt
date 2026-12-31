package com.omnigallery.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.ImageLoader
import coil.decode.VideoFrameDecoder
import com.omnigallery.app.ui.GalleryViewModel
import com.omnigallery.app.ui.OmniGalleryApp

class MainActivity : ComponentActivity() {

    private fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 33) {
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

    private fun hasMediaPermission(): Boolean {
        if (requiredPermissions().all {
                ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
            }
        ) return true
        // Android 14+ partial access: user selected specific photos.
        if (Build.VERSION.SDK_INT >= 34) {
            return ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            ) == PackageManager.PERMISSION_GRANTED
        }
        return false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Coil with video frame support for thumbnails.
        coil.Coil.setImageLoader(
            ImageLoader.Builder(this)
                .components { add(VideoFrameDecoder.Factory()) }
                .crossfade(false)
                .build()
        )

        setContent {
            val vm: GalleryViewModel = viewModel()
            var hasPermission by remember { mutableStateOf(hasMediaPermission()) }
            val launcher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) {
                hasPermission = hasMediaPermission()
                if (hasPermission) vm.refresh()
            }
            androidx.compose.runtime.LaunchedEffect(hasPermission) {
                if (hasPermission) vm.refresh()
            }
            OmniGalleryApp(
                vm = vm,
                hasPermission = hasPermission,
                onRequestPermission = {
                    val perms = requiredPermissions().toMutableList()
                    if (Build.VERSION.SDK_INT >= 34) {
                        perms += Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                    }
                    launcher.launch(perms.toTypedArray())
                },
            )
        }
    }
}
