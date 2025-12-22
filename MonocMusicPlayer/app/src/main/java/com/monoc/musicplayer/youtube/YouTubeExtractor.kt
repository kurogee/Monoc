package com.monoc.musicplayer.youtube

import android.util.Log
import com.monoc.musicplayer.data.model.YouTubeMedia
import com.monoc.musicplayer.data.model.YouTubeSearchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.services.youtube.YoutubeService
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.TimeUnit

/**
 * NewPipe Extractorを使用したYouTube抽出サービス
 */
class YouTubeExtractor {
    
    private var youtubeService: YoutubeService? = null
    private var initError: String? = null
    
    init {
        try {
            // NewPipe Extractorの初期化
            NewPipe.init(OkHttpDownloader())
            youtubeService = ServiceList.YouTube
            Log.d(TAG, "NewPipe Extractor initialized successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize NewPipe Extractor", e)
            initError = e.message
        }
    }
    
    /**
     * YouTube検索
     */
    suspend fun search(query: String, pageToken: String? = null): YouTubeSearchResult = withContext(Dispatchers.IO) {
        val service = youtubeService
        if (service == null) {
            Log.e(TAG, "YouTube service not initialized: $initError")
            return@withContext YouTubeSearchResult(items = emptyList(), error = "初期化エラー: $initError")
        }
        
        try {
            Log.d(TAG, "Searching for: $query")
            val searchExtractor = service.getSearchExtractor(query)
            searchExtractor.fetchPage()
            
            val page = searchExtractor.initialPage
            Log.d(TAG, "Got ${page.items.size} items")
            
            val items = page.items
                .filterIsInstance<StreamInfoItem>()
                .map { item ->
                    YouTubeMedia(
                        id = extractVideoId(item.url),
                        title = item.name,
                        artist = item.uploaderName ?: "Unknown",
                        duration = item.duration * 1000, // 秒からミリ秒へ
                        thumbnailUrl = item.thumbnails.firstOrNull()?.url
                    )
                }
            
            Log.d(TAG, "Filtered to ${items.size} stream items")
            YouTubeSearchResult(items = items)
        } catch (e: Exception) {
            Log.e(TAG, "Search failed", e)
            YouTubeSearchResult(items = emptyList(), error = "検索エラー: ${e.message}")
        }
    }
    
    /**
     * YouTube Music検索（音楽に特化）
     */
    suspend fun searchMusic(query: String): YouTubeSearchResult = withContext(Dispatchers.IO) {
        val service = youtubeService
        if (service == null) {
            return@withContext YouTubeSearchResult(items = emptyList(), error = "初期化エラー: $initError")
        }
        
        try {
            Log.d(TAG, "Searching music for: $query")
            // YouTube Musicのフィルターを使用
            val searchExtractor = service.getSearchExtractor(
                query,
                listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
                ""
            )
            searchExtractor.fetchPage()
            
            val items = searchExtractor.initialPage.items
                .filterIsInstance<StreamInfoItem>()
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
            
            Log.d(TAG, "Music search found ${items.size} items")
            YouTubeSearchResult(items = items)
        } catch (e: Exception) {
            Log.e(TAG, "Music search failed, falling back to regular search", e)
            // フォールバック：通常検索
            search(query)
        }
    }
    
    /**
     * 動画の音声ストリームURLを取得
     */
    suspend fun getAudioStreamUrl(videoId: String): String? = withContext(Dispatchers.IO) {
        val service = youtubeService ?: return@withContext null
        
        try {
            val url = "https://www.youtube.com/watch?v=$videoId"
            val streamInfo = StreamInfo.getInfo(service, url)
            
            Log.d(TAG, "Audio streams count: ${streamInfo.audioStreams.size}")
            Log.d(TAG, "Video streams count: ${streamInfo.videoStreams.size}")
            
            // 音声ストリームを試す
            var audioUrl = streamInfo.audioStreams
                .sortedByDescending { it.averageBitrate }
                .firstOrNull()
                ?.content
            
            if (audioUrl != null) {
                Log.d(TAG, "Found audio stream URL")
                return@withContext audioUrl
            }
            
            // 音声ストリームがない場合は動画ストリームを使用
            val videoStream = streamInfo.videoStreams
                .sortedByDescending { it.resolution?.replace("p", "")?.toIntOrNull() ?: 0 }
                .firstOrNull()
            
            if (videoStream != null) {
                Log.d(TAG, "Using video stream as fallback: ${videoStream.resolution}")
                return@withContext videoStream.content
            }
            
            Log.e(TAG, "No streams available for video: $videoId")
            null
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get audio stream", e)
            null
        }
    }
    
    /**
     * 動画の詳細情報と音声ストリームを取得
     */
    suspend fun getMediaDetails(videoId: String): YouTubeMedia? = withContext(Dispatchers.IO) {
        val service = youtubeService ?: return@withContext null
        
        try {
            val url = "https://www.youtube.com/watch?v=$videoId"
            Log.d(TAG, "Fetching stream info for: $url")
            val streamInfo = StreamInfo.getInfo(service, url)
            
            Log.d(TAG, "=== Stream Info for $videoId ===")
            Log.d(TAG, "Title: ${streamInfo.name}")
            Log.d(TAG, "Audio streams: ${streamInfo.audioStreams.size}")
            Log.d(TAG, "Video streams: ${streamInfo.videoStreams.size}")
            Log.d(TAG, "Video-only streams: ${streamInfo.videoOnlyStreams.size}")
            
            // 全ストリームの詳細をログ出力
            streamInfo.audioStreams.forEachIndexed { index, stream ->
                Log.d(TAG, "Audio[$index]: bitrate=${stream.averageBitrate}, format=${stream.format?.name}, mimeType=${stream.format?.mimeType}, url=${stream.content?.take(100)}")
            }
            streamInfo.videoStreams.forEachIndexed { index, stream ->
                Log.d(TAG, "Video[$index]: resolution=${stream.resolution}, format=${stream.format?.name}, isVideoOnly=${stream.isVideoOnly}")
            }
            
            var streamUrl: String? = null
            var isAudioOnly = true
            
            // 1. 音声ストリームを優先（あれば）
            val audioStream = streamInfo.audioStreams
                .filter { it.content != null && it.content.isNotEmpty() }
                .sortedByDescending { it.averageBitrate }
                .firstOrNull()
            
            if (audioStream != null && !audioStream.content.isNullOrEmpty()) {
                streamUrl = audioStream.content
                Log.d(TAG, "Selected audio stream: bitrate=${audioStream.averageBitrate}, format=${audioStream.format?.name}")
            }
            
            // 2. 音声がない場合は動画ストリーム（音声付き）を使用
            if (streamUrl == null) {
                val videoStream = streamInfo.videoStreams
                    .filter { !it.isVideoOnly && it.content != null && it.content.isNotEmpty() }
                    .sortedByDescending { it.resolution?.replace("p", "")?.toIntOrNull() ?: 0 }
                    .firstOrNull()
                
                if (videoStream != null && !videoStream.content.isNullOrEmpty()) {
                    streamUrl = videoStream.content
                    isAudioOnly = false
                    Log.d(TAG, "Selected video stream (with audio): ${videoStream.resolution}")
                }
            }
            
            // 3. それでもない場合は動画のみのストリームでも試す（音声なしかもしれないが）
            if (streamUrl == null) {
                val anyVideoStream = streamInfo.videoStreams
                    .filter { it.content != null && it.content.isNotEmpty() }
                    .sortedByDescending { it.resolution?.replace("p", "")?.toIntOrNull() ?: 0 }
                    .firstOrNull()
                
                if (anyVideoStream != null && !anyVideoStream.content.isNullOrEmpty()) {
                    streamUrl = anyVideoStream.content
                    isAudioOnly = false
                    Log.d(TAG, "Selected any video stream: ${anyVideoStream.resolution}")
                }
            }
            
            if (streamUrl == null) {
                Log.e(TAG, "No playable streams found for $videoId")
                Log.e(TAG, "All audio streams content null check:")
                streamInfo.audioStreams.forEach { 
                    Log.e(TAG, "  content isNull=${it.content == null}, isEmpty=${it.content?.isEmpty()}")
                }
                return@withContext null
            }
            
            Log.d(TAG, "Final stream URL (first 100 chars): ${streamUrl.take(100)}")
            
            YouTubeMedia(
                id = videoId,
                title = streamInfo.name,
                artist = streamInfo.uploaderName,
                duration = streamInfo.duration * 1000,
                thumbnailUrl = streamInfo.thumbnails.firstOrNull()?.url,
                streamUrl = streamUrl,
                isAudioOnly = isAudioOnly
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get media details for $videoId", e)
            null
        }
    }
            
            YouTubeMedia(
                id = videoId,
                title = streamInfo.name,
                artist = streamInfo.uploaderName,
                duration = streamInfo.duration * 1000,
                thumbnailUrl = streamInfo.thumbnails.firstOrNull()?.url,
                streamUrl = streamUrl,
                isAudioOnly = isAudioOnly
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get media details", e)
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
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
    
    override fun execute(request: org.schabi.newpipe.extractor.downloader.Request): Response {
        val httpMethod = request.httpMethod()
        val dataToSend = request.dataToSend()
        
        // リクエストボディの作成（POSTの場合）
        val requestBody = if (dataToSend != null && dataToSend.isNotEmpty()) {
            dataToSend.toRequestBody()
        } else if (httpMethod == "POST" || httpMethod == "PUT") {
            ByteArray(0).toRequestBody()
        } else {
            null
        }
        
        val requestBuilder = Request.Builder()
            .url(request.url())
            .method(httpMethod, requestBody)
        
        // ヘッダーを追加
        request.headers().forEach { (key, values) ->
            values.forEach { value ->
                requestBuilder.addHeader(key, value)
            }
        }
        
        // User-Agentを設定（既存のものがなければ）
        if (!request.headers().containsKey("User-Agent")) {
            requestBuilder.header("User-Agent", USER_AGENT)
        }
        
        // Accept-Languageを設定
        if (!request.headers().containsKey("Accept-Language")) {
            requestBuilder.header("Accept-Language", "en-US,en;q=0.9")
        }
        
        Log.d(TAG, "HTTP Request: $httpMethod ${request.url()}")
        
        val response = client.newCall(requestBuilder.build()).execute()
        
        Log.d(TAG, "HTTP Response: ${response.code} ${response.message}")
        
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
        private const val TAG = "OkHttpDownloader"
        private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    }
}

private const val TAG = "YouTubeExtractor"
