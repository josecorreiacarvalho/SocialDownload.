package com.jcorreiacarvalho.socialdownload

import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.Arguments
import com.facebook.react.modules.core.DeviceEventManagerModule

import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.ffmpeg.FFmpeg

import java.io.File

class SocialDownloaderModule(
    private val context: ReactApplicationContext
) : ReactContextBaseJavaModule(context) {

    private var inicializado = false

    override fun getName(): String {
        return "SocialDownloader"
    }

    @Synchronized
    private fun prepararMotor() {
        if (inicializado) return

        YoutubeDL.getInstance().init(context)
        FFmpeg.getInstance().init(context)

        inicializado = true
    }

    @ReactMethod
    fun inicializar(promise: Promise) {
        Thread {
            try {
                prepararMotor()
                promise.resolve(true)

            } catch (erro: Exception) {
                promise.reject(
                    "ERRO_INICIALIZACAO",
                    erro.message,
                    erro
                )
            }
        }.start()
    }

    @ReactMethod
    fun baixarVideo(
        link: String,
        nome: String,
        promise: Promise
    ) {
        Thread {
            var arquivo: File? = null

            try {
                prepararMotor()

                val pasta = File(
                    context.filesDir,
                    "videos"
                )

                if (!pasta.exists()) {
                    pasta.mkdirs()
                }

                require(
                    nome.matches(
                        Regex("[a-zA-Z0-9_-]+\\.mp4")
                    )
                ) {
                    "Nome de arquivo inválido."
                }

                val destino = File(pasta, nome)
                arquivo = destino

                val request = YoutubeDLRequest(link)

                request.addOption("--no-playlist")
                request.addOption("--no-warnings")
                request.addOption("--no-cache-dir")
                request.addOption("--socket-timeout", "20")
                request.addOption("--retries", "2")

                request.addOption(
                    "-f",
                    "best[ext=mp4]/bestvideo[ext=mp4]+bestaudio[ext=m4a]/best"
                )

                request.addOption(
                    "--merge-output-format",
                    "mp4"
                )

                request.addOption(
                    "--remux-video",
                    "mp4"
                )

                request.addOption(
                    "-o",
                    destino.absolutePath
                )

                YoutubeDL.getInstance().execute(
                    request,
                    nome
                ) { progresso, _, _ ->

                    val evento = Arguments.createMap()

                    evento.putString("nome", nome)

                    evento.putDouble(
                        "progresso",
                        progresso.toDouble()
                            .coerceIn(0.0, 99.0)
                    )

                    context
                        .getJSModule(
                            DeviceEventManagerModule
                                .RCTDeviceEventEmitter::class.java
                        )
                        .emit(
                            "SocialDownloadProgresso",
                            evento
                        )
                }

                if (!destino.exists() ||
                    destino.length() == 0L
                ) {
                    throw Exception(
                        "O arquivo de vídeo não foi encontrado."
                    )
                }

                val resultado = Arguments.createMap()

                resultado.putString(
                    "uri",
                    "file://${destino.absolutePath}"
                )

                resultado.putString("nome", nome)

                resultado.putDouble(
                    "tamanho",
                    destino.length().toDouble()
                )

                promise.resolve(resultado)

            } catch (erro: Exception) {

                arquivo?.delete()

                promise.reject(
                    "ERRO_DOWNLOAD",
                    erro.message,
                    erro
                )
            }
        }.start()
    }

    @ReactMethod
    fun addListener(eventName: String) {
    }

    @ReactMethod
    fun removeListeners(count: Int) {
    }
}