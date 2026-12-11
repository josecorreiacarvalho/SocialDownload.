package com.jcorreiacarvalho.socialdownload

import android.webkit.CookieManager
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
import java.net.URI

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

    private fun criarArquivoCookies(): File? {
        val gerenciador = CookieManager.getInstance()

        val cookies = gerenciador.getCookie(
            "https://www.instagram.com/"
        ) ?: return null

        val linhas = cookies.split(";").mapNotNull { item ->
            val partes = item.trim().split("=", limit = 2)

            if (partes.size != 2) {
                null
            } else {
                val nome = partes[0].trim()
                val valor = partes[1].trim()

                if (
                    nome.isEmpty() ||
                    nome.any { it == '\t' || it == '\n' || it == '\r' } ||
                    valor.any { it == '\t' || it == '\n' || it == '\r' }
                ) {
                    null
                } else {
                    ".instagram.com\tTRUE\t/\tTRUE\t0\t$nome\t$valor"
                }
            }
        }

        if (linhas.isEmpty()) return null

        val arquivo = File.createTempFile(
            "instagram_",
            ".txt",
            context.cacheDir
        )

        try {
            arquivo.writeText(
                "# Netscape HTTP Cookie File\n" +
                    linhas.joinToString("\n") + "\n"
            )

            return arquivo

        } catch (erro: Exception) {
            arquivo.delete()
            throw erro
        }
    }

    @ReactMethod
    fun inicializar(promise: Promise) {
        Thread {
            try {
                prepararMotor()
                promise.resolve(true)

            } catch (erro: Throwable) {
                promise.reject(
                    "ERRO_INICIALIZACAO",
                    "Não foi possível inicializar o motor de download."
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
            var arquivoCookies: File? = null

            try {
                val url = URI(link)
                val host = url.host?.lowercase() ?: ""

                require(
                    url.scheme == "https" &&
                    (
                        host == "instagram.com" ||
                        host.endsWith(".instagram.com")
                    )
                ) {
                    "Link do Instagram inválido."
                }

                require(
                    nome.matches(
                        Regex("[a-zA-Z0-9_-]+\\.mp4")
                    )
                ) {
                    "Nome de arquivo inválido."
                }

                prepararMotor()

                val pasta = File(
                    context.filesDir,
                    "videos"
                )

                if (!pasta.exists()) {
                    pasta.mkdirs()
                }

                val destino = File(pasta, nome)
                arquivo = destino

                val request = YoutubeDLRequest(link)

                arquivoCookies = criarArquivoCookies()

                arquivoCookies?.let {
                    request.addOption(
                        "--cookies",
                        it.absolutePath
                    )
                }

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

                if (
                    !destino.exists() ||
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

            } catch (erro: Throwable) {

                arquivo?.delete()

                val detalhe = erro.message.orEmpty()

                val mensagem = when {
                    detalhe.contains(
                        "login",
                        ignoreCase = true
                    ) ||
                    detalhe.contains(
                        "rate-limit",
                        ignoreCase = true
                    ) ||
                    detalhe.contains(
                        "not available",
                        ignoreCase = true
                    ) ->
                        "O Instagram recusou o acesso. Verifique o login e a disponibilidade do vídeo."

                    else ->
                        "Não foi possível baixar o vídeo do Instagram."
                }

                promise.reject(
                    "ERRO_DOWNLOAD",
                    mensagem
                )

            } finally {
                arquivoCookies?.delete()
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