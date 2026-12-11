package com.openvid

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import com.openvid.ai.AppGraph

class OpenVidApp : Application(), ImageLoaderFactory {
    val graph by lazy { AppGraph(this) }
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components { add(VideoFrameDecoder.Factory()) }
        .crossfade(true)
        .build()
}
