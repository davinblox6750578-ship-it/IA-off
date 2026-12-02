package com.nexus.offlineai

import android.content.Context
import android.graphics.Bitmap
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.genai.llminference.GraphOptions
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import java.io.File

class Engine(private val ctx: Context) {

    val modelFile: File = File(ctx.filesDir, "model.task")

    private var llm: LlmInference? = null
    private var session: LlmInferenceSession? = null

    fun hasModel(): Boolean = modelFile.exists() && modelFile.length() > 0

    fun load() {
        session?.close()
        llm?.close()
        val opts = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(modelFile.absolutePath)
            .setMaxTokens(2048)
            .setMaxNumImages(1)
            .build()
        llm = LlmInference.createFromOptions(ctx, opts)
        newSession()
    }

    fun newSession() {
        val l = llm ?: return
        session?.close()
        val sOpts = LlmInferenceSession.LlmInferenceSessionOptions.builder()
            .setTopK(40)
            .setTopP(0.95f)
            .setTemperature(0.8f)
            .setGraphOptions(
                GraphOptions.builder().setEnableVisionModality(true).build()
            )
            .build()
        session = LlmInferenceSession.createFromOptions(l, sOpts)
    }

    fun ask(prompt: String, bmp: Bitmap?, onPart: (String, Boolean) -> Unit) {
        val s = session ?: throw IllegalStateException("Modelo não carregado")
        s.addQueryChunk(prompt)
        if (bmp != null) s.addImage(BitmapImageBuilder(bmp).build())
        s.generateResponseAsync { part, done -> onPart(part, done) }
    }
}
