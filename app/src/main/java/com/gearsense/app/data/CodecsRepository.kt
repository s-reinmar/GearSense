package com.gearsense.app.data

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import java.util.Locale

enum class CodecMediaType {
  Video,
  Audio,
}

enum class CodecDirection {
  Decoder,
  Encoder,
}

data class MediaCodecItem(
  val id: String,
  val codecName: String,
  val mimeType: String,
  val readableFormat: String,
  val mediaType: CodecMediaType,
  val direction: CodecDirection,
  val isHardwareAccelerated: Boolean,
)

class CodecsRepository {
  fun loadCodecs(): List<MediaCodecItem> {
    val codecInfos = runCatching {
      MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.toList()
    }.getOrDefault(emptyList())

    val items = mutableListOf<MediaCodecItem>()

    for (info in codecInfos) {
      val direction = if (info.isEncoder) CodecDirection.Encoder else CodecDirection.Decoder
      val isHardware = resolveHardwareAcceleration(info)

      for (mime in info.supportedTypes) {
        val lowerMime = mime.lowercase(Locale.ROOT)
        val mediaType = when {
          lowerMime.startsWith("video/") -> CodecMediaType.Video
          lowerMime.startsWith("audio/") -> CodecMediaType.Audio
          else -> continue
        }

        items += MediaCodecItem(
          id = "${info.name}|$lowerMime|${direction.name}",
          codecName = info.name,
          mimeType = lowerMime,
          readableFormat = mapMimeToReadableName(lowerMime),
          mediaType = mediaType,
          direction = direction,
          isHardwareAccelerated = isHardware,
        )
      }
    }

    return items.sortedWith(
      compareBy<MediaCodecItem> { it.readableFormat }
        .thenByDescending { it.isHardwareAccelerated }
        .thenBy { it.codecName }
    )
  }

  private fun resolveHardwareAcceleration(info: MediaCodecInfo): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      return info.isHardwareAccelerated && !info.isSoftwareOnly
    }

    val lowerName = info.name.lowercase(Locale.ROOT)
    val looksSoftware = lowerName.startsWith("omx.google.") ||
      lowerName.startsWith("c2.android.") ||
      lowerName.startsWith("omx.ffmpeg.") ||
      lowerName.contains(".sw.") ||
      lowerName.contains("software")
    return !looksSoftware
  }

  private fun mapMimeToReadableName(mimeType: String): String {
    return when (mimeType) {
      // Video
      "video/avc" -> "H.264 (AVC)"
      "video/hevc" -> "H.265 (HEVC)"
      "video/av01" -> "AV1"
      "video/x-vnd.on2.vp9" -> "VP9"
      "video/x-vnd.on2.vp8" -> "VP8"
      "video/dolby-vision" -> "Dolby Vision"
      "video/mp4v-es" -> "MPEG-4"
      "video/3gpp" -> "H.263"
      "video/mpeg2" -> "MPEG-2"
      "video/apv" -> "APV"
      "video/raw" -> "RAW Video"

      // Audio
      "audio/mp4a-latm" -> "AAC"
      "audio/mpeg" -> "MP3"
      "audio/mpeg-l1" -> "MPEG Audio L1"
      "audio/mpeg-l2" -> "MPEG Audio L2"
      "audio/opus" -> "Opus"
      "audio/vorbis" -> "Vorbis"
      "audio/flac" -> "FLAC (bezstratny)"
      "audio/raw" -> "PCM (nieskompresowany)"
      "audio/3gpp" -> "AMR-NB"
      "audio/amr-wb" -> "AMR-WB"
      "audio/g711-alaw" -> "G.711 A-law"
      "audio/g711-mlaw" -> "G.711 µ-law"
      "audio/ac3" -> "Dolby Digital (AC-3)"
      "audio/eac3" -> "Dolby Digital Plus (E-AC-3)"
      "audio/eac3-joc" -> "Dolby Atmos (E-AC-3 JOC)"
      "audio/ac4" -> "Dolby AC-4"
      "audio/gsm" -> "GSM"
      "audio/mpegh-mha1", "audio/mpegh-mhm1" -> "MPEG-H 3D Audio"
      "audio/alac" -> "ALAC (Apple Lossless)"
      "audio/vnd.dts" -> "DTS"
      "audio/vnd.dts.hd" -> "DTS-HD"

      else -> {
        val subtype = mimeType.substringAfter('/', mimeType)
          .removePrefix("x-vnd.")
          .removePrefix("vnd.")
          .uppercase(Locale.ROOT)
        subtype
      }
    }
  }
}
