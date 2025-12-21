package com.monoc.musicplayer.youtube

import com.monoc.musicplayer.data.model.YouTubeMedia
import com.monoc.musicplayer.data.model.YouTubeSearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.services.youtube.YoutubeService
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.util.concurrent.TimeUnit

/**
 * NewPipe Extractorを使用したYouTube抽出サービス
 */
class YouTubeExtractor {
    
    private val youtubeService: YoutubeService
    
    init {
        // NewPipe Extractorの初期化
        NewPipe.init(OkHttpDownloader())
        youtubeService = ServiceList.YouTube
    }
    
    /**
     * YouTube検索
     */
    suspend fun search(query: String, pageToken: String? = null): YouTubeSearchResult = withContext(Dispatchers.IO) {
        try {
            val searchExtractor = youtubeService.getSearchExtractor(query)
            searchExtractor.fetchPage()
            
            val items = searchExtractor.initialPage.items
                .filterIsInstance<org.schabi.newpipe.extractor.stream.StreamInfoItem>()
                .map { item ->
                    YouTubeMedia(
                        id = extractVideoId(item.url),
                        title = item.name,
                        artist = item.uploaderName ?: "Unknown",
                        duration = item.duration * 1000, // 秒からミリ秒へ
                        thumbnailUrl = item.thumbnails.firstOrNull()?.url
                    )
                }
            
            YouTubeSearchResult(items = items)
        } catch (e: Exception) {
            e.printStackTrace()
            YouTubeSearchResult(items = emptyList())
        }
    }
    
    /**
     * YouTube Music検索（音楽に特化）
     */
    suspend fun searchMusic(query: String): YouTubeSearchResult = withContext(Dispatchers.IO) {
        try {
            // YouTube Musicのフィルターを使用
            val searchExtractor = youtubeService.getSearchExtractor(
                query,
                listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
                ""
            )
            searchExtractor.fetchPage()
            
            val items = searchExtractor.initialPage.items
                .filterIsInstance<org.schabi.newpipe.extractor.stream.StreamInfoItem>()
                .map { item ->
                    YouTubeMedia(
                        id = extractVideoId(item.url),
                        title = item.name,
                        artist = item.uploaderName ?: "Unknown",
                        duration = item.duration * 1000,
                        thumbnailUrl = item.thumbnails.firstOrNull()?.url,
                        isAudioOnly = true
                    )
                }
            
            YouTubeSearchResult(items = items)
        } catch (e: Exception) {
            e.printStackTrace()
            // フォールバック：通常検索
            search(query)
        }
    }
    
    /**
     * 動画の音声ストリームURLを取得
     */
    suspend fun getAudioStreamUrl(videoId: String): String? = withContext(Dispatchers.IO) {
        try {
            val url = "https://www.youtube.com/watch?v=$videoId"
            val streamInfo = StreamInfo.getInfo(youtubeService, url)
            
            // 最高品質の音声ストリームを選択
            val audioStream = streamInfo.audioStreams
                .filter { it.isUrl }
                .maxByOrNull { it.averageBitrate }
            
            audioStream?.content
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    
    /**
     * 動画の詳細情報と音声ストリームを取得
     */
    suspend fun getMediaDetails(videoId: String): YouTubeMedia? = withContext(Dispatchers.IO) {
        try {
            val url = "https://www.youtube.com/watch?v=$videoId"
            val streamInfo = StreamInfo.getInfo(youtubeService, url)
            
            // 最高品質の音声ストリームを選択
            val audioStream = streamInfo.audioStreams
                .filter { it.isUrl }
                .maxByOrNull { it.averageBitrate }
            
            YouTubeMedia(
                id = videoId,
                title = streamInfo.name,
                artist = streamInfo.uploaderName,
                duration = streamInfo.duration * 1000,
                thumbnailUrl = streamInfo.thumbnails.firstOrNull()?.url,
                streamUrl = audioStream?.content,
                isAudioOnly = true
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    
    /**
     * 動画URLからIDを抽出
     */
    private fun extractVideoId(url: String): String {
        return url
            .replace("https://www.youtube.com/watch?v=", "")
            .replace("https://youtu.be/", "")
            .substringBefore("&")
            .substringBefore("?")
    }
    
    /**
     * URLがYouTubeかどうかを判定
     */
    fun isYouTubeUrl(url: String): Boolean {
        return url.contains("youtube.com") || url.contains("youtu.be")
    }
    
    /**
     * URLからビデオIDを取得
     */
    fun getVideoIdFromUrl(url: String): String? {
        return try {
            when {
                url.contains("youtube.com/watch") -> {
                    url.substringAfter("v=").substringBefore("&")
                }
                url.contains("youtu.be/") -> {
                    url.substringAfter("youtu.be/").substringBefore("?")
                }
                url.contains("youtube.com/shorts/") -> {
                    url.substringAfter("shorts/").substringBefore("?")
                }
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }
}

/**
 * OkHttpを使用したNewPipe用ダウンローダー
 */
class OkHttpDownloader : Downloader() {
    
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
    
    override fun execute(request: org.schabi.newpipe.extractor.downloader.Request): Response {
        val requestBuilder = Request.Builder()
            .url(request.url())
            .method(request.httpMethod(), null)
        
        // ヘッダーを追加
        request.headers().forEach { (key, values) ->
            values.forEach { value ->
                requestBuilder.addHeader(key, value)
            }
        }
        
        // User-Agentを設定
        requestBuilder.header("User-Agent", USER_AGENT)
        
        val response = client.newCall(requestBuilder.build()).execute()
        
        if (response.code == 429) {
            throw ReCaptchaException("reCaptcha Challenge requested", request.url())
        }
        
        val responseBody = response.body?.string() ?: ""
        
        return Response(
            response.code,
            response.message,
            response.headers.toMultimap(),
            responseBody,
            response.request.url.toString()
        )
    }
    
    companion object {
        private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    }
}
