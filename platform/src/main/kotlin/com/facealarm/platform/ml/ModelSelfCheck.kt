package com.facealarm.platform.ml

import android.content.Context
import android.content.res.AssetManager

object ModelSelfCheck {

    fun hasBundledModel(context: Context): Boolean = runCatching {
        context.assets.open(TfliteEmbedder.ASSET_PATH).use { true }
    }.getOrDefault(false)

    fun createEmbedder(context: Context): FaceEmbedder {
        val deep = if (hasBundledModel(context)) TfliteEmbedder.create(context) else null
        return deep ?: GeometricEmbedder()
    }

    fun assetSize(context: Context, path: String): Long = runCatching {
        context.assets.openFd(path).use { it.declaredLength }
    }.getOrDefault(0L)

    fun describe(context: Context): String {
        val assets: AssetManager = context.assets
        return runCatching {
            val list = assets.list("models")?.joinToString(", ") ?: ""
            "models: [$list]"
        }.getOrDefault("models: []")
    }
}