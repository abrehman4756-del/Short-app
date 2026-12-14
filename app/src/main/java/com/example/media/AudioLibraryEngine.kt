package com.example.media

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

data class BuiltinAudioPreset(
    val id: String,
    val title: String,
    val category: String,
    val isSfx: Boolean,
    val durationMs: Long,
    val bpm: Int
)

object AudioLibraryEngine {

    val builtinTracks: List<BuiltinAudioPreset> = listOf(
        BuiltinAudioPreset("lofi_chill", "Midnight Lo-Fi Beat", "Music • Chill", false, 16_000L, 84),
        BuiltinAudioPreset("synth_pop", "Neon Pulse Synth", "Music • Upbeat", false, 14_000L, 118),
        BuiltinAudioPreset("cinematic_pad", "Cinematic Horizon", "Music • Film", false, 18_000L, 72),
        BuiltinAudioPreset("trap_groove", "Urban Beat Drop", "Music • Energetic", false, 12_000L, 130),
        BuiltinAudioPreset("acoustic_spark", "Morning Plucks", "Music • Vlog", false, 15_000L, 102),
        BuiltinAudioPreset("sfx_whoosh", "Air Whoosh", "SFX • Transition", true, 900L, 0),
        BuiltinAudioPreset("sfx_pop", "Bubble Pop", "SFX • UI", true, 450L, 0),
        BuiltinAudioPreset("sfx_boom", "Sub Bass Impact", "SFX • Cinema", true, 1_400L, 0),
        BuiltinAudioPreset("sfx_chime", "Sparkle Chime", "SFX • Accent", true, 1_200L, 0),
        BuiltinAudioPreset("sfx_riser", "Tension Riser", "SFX • Build", true, 2_200L, 0)
    )

    suspend fun ensureBuiltinAudioFile(context: Context, preset: BuiltinAudioPreset): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "builtin_audio").apply { mkdirs() }
            val outFile = File(dir, "${preset.id}.wav")
            if (outFile.exists() && outFile.length() > 1024L) {
                return@withContext outFile
            }
            val sampleRate = 22050
            val totalSamples = ((preset.durationMs / 1000.0) * sampleRate).toInt().coerceAtLeast(2205)
            val pcm = ShortArray(totalSamples)

            when (preset.id) {
                "lofi_chill" -> synthesizeProgression(pcm, sampleRate, doubleArrayOf(220.0, 261.63, 196.0, 174.61), beatHz = 1.4, warmPad = true)
                "synth_pop" -> synthesizeProgression(pcm, sampleRate, doubleArrayOf(261.63, 329.63, 392.0, 440.0), beatHz = 2.0, warmPad = false)
                "cinematic_pad" -> synthesizeAmbientPad(pcm, sampleRate, doubleArrayOf(130.81, 196.0, 246.94, 293.66))
                "trap_groove" -> synthesizeBeatDrop(pcm, sampleRate)
                "acoustic_spark" -> synthesizeArpeggio(pcm, sampleRate, doubleArrayOf(293.66, 369.99, 440.0, 587.33))
                "sfx_whoosh" -> synthesizeWhoosh(pcm, sampleRate)
                "sfx_pop" -> synthesizePop(pcm, sampleRate)
                "sfx_boom" -> synthesizeBoom(pcm, sampleRate)
                "sfx_chime" -> synthesizeChime(pcm, sampleRate)
                else -> synthesizeRiser(pcm, sampleRate)
            }

            writeWavFile(outFile, pcm, sampleRate)
            outFile
        }

    private fun synthesizeProgression(
        pcm: ShortArray,
        sr: Int,
        chords: DoubleArray,
        beatHz: Double,
        warmPad: Boolean
    ) {
        val chordLen = pcm.size / chords.size
        for (i in pcm.indices) {
            val t = i.toDouble() / sr
            val cIdx = (i / chordLen).coerceAtMost(chords.lastIndex)
            val root = chords[cIdx]
            val localT = (i % chordLen).toDouble() / sr
            val env = (1.0 - exp(-localT * 12.0)) * exp(-localT * 0.45)
            val kickPhase = (t * beatHz) % 1.0
            val kick = if (kickPhase < 0.14) {
                val freq = 130.0 * exp(-kickPhase * 18.0) + 42.0
                sin(2.0 * PI * freq * kickPhase) * exp(-kickPhase * 22.0) * 0.45
            } else 0.0
            val chord = (sin(2.0 * PI * root * t) +
                0.65 * sin(2.0 * PI * root * 1.25 * t) +
                0.5 * sin(2.0 * PI * root * 1.5 * t)) * (if (warmPad) 0.22 else 0.18) * env
            val sample = (chord + kick).coerceIn(-0.95, 0.95)
            pcm[i] = (sample * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun synthesizeAmbientPad(pcm: ShortArray, sr: Int, notes: DoubleArray) {
        for (i in pcm.indices) {
            val t = i.toDouble() / sr
            val fade = ((i.toDouble() / (sr * 1.5)).coerceAtMost(1.0)) *
                (((pcm.size - i).toDouble() / (sr * 1.5)).coerceAtMost(1.0))
            var sum = 0.0
            for (n in notes) {
                sum += sin(2.0 * PI * n * t) + 0.35 * sin(2.0 * PI * (n * 1.004) * t)
            }
            val sample = (sum / notes.size) * 0.38 * fade
            pcm[i] = (sample.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun synthesizeBeatDrop(pcm: ShortArray, sr: Int) {
        for (i in pcm.indices) {
            val t = i.toDouble() / sr
            val step = ((t * 4.33) % 4.0)
            val kick = if (step % 1.0 < 0.15) {
                val lt = step % 1.0
                sin(2.0 * PI * (110.0 * exp(-lt * 16.0) + 48.0) * lt) * exp(-lt * 16.0) * 0.55
            } else 0.0
            val hat = if ((step * 2.0) % 1.0 < 0.04) {
                ((Math.sin(i * 12.9898) * 43758.5453) % 1.0) * 0.14
            } else 0.0
            val bass = sin(2.0 * PI * 55.0 * t) * 0.28
            pcm[i] = ((kick + hat + bass).coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun synthesizeArpeggio(pcm: ShortArray, sr: Int, notes: DoubleArray) {
        val stepSamples = sr / 6
        for (i in pcm.indices) {
            val note = notes[(i / stepSamples) % notes.size]
            val localT = (i % stepSamples).toDouble() / sr
            val env = exp(-localT * 9.0)
            val pluck = (sin(2.0 * PI * note * localT) + 0.4 * sin(2.0 * PI * note * 2.0 * localT)) * env * 0.45
            pcm[i] = (pluck.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun synthesizeWhoosh(pcm: ShortArray, sr: Int) {
        var lp = 0.0
        for (i in pcm.indices) {
            val p = i.toDouble() / pcm.size
            val env = sin(PI * p)
            val noise = (((i * 1103515245 + 12345) and 0x7fffffff).toDouble() / Int.MAX_VALUE) * 2.0 - 1.0
            val alpha = 0.05 + 0.25 * env
            lp += alpha * (noise - lp)
            pcm[i] = ((lp * env * 0.85).coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun synthesizePop(pcm: ShortArray, sr: Int) {
        for (i in pcm.indices) {
            val t = i.toDouble() / sr
            val freq = 320.0 + (t / (pcm.size.toDouble() / sr)) * 780.0
            val env = exp(-t * 18.0)
            val s = sin(2.0 * PI * freq * t) * env * 0.7
            pcm[i] = (s.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun synthesizeBoom(pcm: ShortArray, sr: Int) {
        for (i in pcm.indices) {
            val t = i.toDouble() / sr
            val freq = 140.0 * exp(-t * 4.5) + 38.0
            val env = exp(-t * 2.8)
            val s = sin(2.0 * PI * freq * t) * env * 0.85
            pcm[i] = (s.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun synthesizeChime(pcm: ShortArray, sr: Int) {
        val bells = doubleArrayOf(880.0, 1174.66, 1318.51, 1760.0)
        for (i in pcm.indices) {
            val t = i.toDouble() / sr
            var sum = 0.0
            bells.forEachIndexed { idx, f ->
                val delay = idx * 0.09
                if (t >= delay) {
                    val lt = t - delay
                    sum += sin(2.0 * PI * f * lt) * exp(-lt * 4.5) * 0.28
                }
            }
            pcm[i] = (sum.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun synthesizeRiser(pcm: ShortArray, sr: Int) {
        for (i in pcm.indices) {
            val p = i.toDouble() / pcm.size
            val t = i.toDouble() / sr
            val freq = 110.0 + p * p * 880.0
            val s = sin(2.0 * PI * freq * t) * (p * 0.75)
            pcm[i] = (s.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    fun writeWavFile(file: File, pcm: ShortArray, sampleRate: Int) {
        val byteData = ByteArray(pcm.size * 2)
        ByteBuffer.wrap(byteData).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm)
        val totalAudioLen = byteData.size
        val totalDataLen = totalAudioLen + 36
        val byteRate = sampleRate * 2

        FileOutputStream(file).use { out ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray())
                putInt(totalDataLen)
                put("WAVE".toByteArray())
                put("fmt ".toByteArray())
                putInt(16) // Subchunk1Size
                putShort(1) // PCM
                putShort(1) // Mono
                putInt(sampleRate)
                putInt(byteRate)
                putShort(2) // BlockAlign
                putShort(16) // BitsPerSample
                put("data".toByteArray())
                putInt(totalAudioLen)
            }
            out.write(header.array())
            out.write(byteData)
        }
    }

    suspend fun extractAudioFromVideo(
        context: Context,
        videoUri: Uri,
        titleHint: String = "Extracted Audio"
    ): Pair<File, Long>? = withContext(Dispatchers.IO) {
        val outDir = File(context.filesDir, "extracted_audio").apply { mkdirs() }
        val outFile = File(outDir, "extracted_${UUID.randomUUID().toString().take(8)}.m4a")
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(context, videoUri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }
            if (audioTrackIndex == -1 || audioFormat == null) return@withContext null

            extractor.selectTrack(audioTrackIndex)
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxerTrackIndex = muxer.addTrack(audioFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(512 * 1024)
            val info = android.media.MediaCodec.BufferInfo()
            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = extractor.sampleTime
                info.flags = extractor.sampleFlags
                muxer.writeSampleData(muxerTrackIndex, buffer, info)
                extractor.advance()
            }
            val durationMs = getAudioDurationMs(context, Uri.fromFile(outFile))
            outFile to durationMs
        } catch (_: Exception) {
            outFile.delete()
            null
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    fun getAudioDurationMs(context: Context, uri: Uri): Long {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, uri)
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 5000L
        } catch (_: Exception) {
            5000L
        } finally {
            runCatching { mmr.release() }
        }
    }

    suspend fun computeWaveformSamples(context: Context, uri: Uri, buckets: Int = 48): List<Float> =
        withContext(Dispatchers.IO) {
            // Fast path for WAV files
            val path = uri.path
            if (uri.scheme == "file" && path != null && path.endsWith(".wav")) {
                val file = File(path)
                if (file.exists() && file.length() > 44) {
                    val bytes = file.readBytes()
                    val dataStart = 44
                    val totalShorts = (bytes.size - dataStart) / 2
                    val step = (totalShorts / buckets).coerceAtLeast(1)
                    val out = ArrayList<Float>(buckets)
                    val bb = ByteBuffer.wrap(bytes, dataStart, bytes.size - dataStart)
                        .order(ByteOrder.LITTLE_ENDIAN)
                    val sBuf = bb.asShortBuffer()
                    for (b in 0 until buckets) {
                        var peak = 0f
                        val start = b * step
                        val end = minOf(start + step, totalShorts)
                        var idx = start
                        while (idx < end) {
                            val v = abs(sBuf.get(idx).toInt()) / 32768f
                            if (v > peak) peak = v
                            idx += maxOf(1, step / 16)
                        }
                        out.add(peak.coerceIn(0.12f, 1f))
                    }
                    return@withContext out
                }
            }

            // Fallback via MediaExtractor frame size envelope
            val extractor = MediaExtractor()
            val peaks = MutableList(buckets) { 0.25f }
            try {
                extractor.setDataSource(context, uri, null)
                for (i in 0 until extractor.trackCount) {
                    val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("audio/")) {
                        extractor.selectTrack(i)
                        val durUs = extractor.getTrackFormat(i)
                            .let { if (it.containsKey(MediaFormat.KEY_DURATION)) it.getLong(MediaFormat.KEY_DURATION) else 5_000_000L }
                            .coerceAtLeast(1L)
                        val buf = ByteBuffer.allocate(32 * 1024)
                        val bucketMax = FloatArray(buckets)
                        var count = 0
                        while (count < 800) {
                            val size = extractor.readSampleData(buf, 0)
                            if (size < 0) break
                            val idx = ((extractor.sampleTime.toFloat() / durUs) * buckets).toInt()
                                .coerceIn(0, buckets - 1)
                            val norm = (size / 2048f).coerceIn(0.15f, 1f)
                            if (norm > bucketMax[idx]) bucketMax[idx] = norm
                            extractor.advance()
                            count++
                        }
                        for (b in 0 until buckets) {
                            if (bucketMax[b] > 0f) peaks[b] = bucketMax[b]
                        }
                        break
                    }
                }
            } catch (_: Exception) {
            } finally {
                runCatching { extractor.release() }
            }
            peaks
        }

    fun createVoiceRecorder(context: Context): Pair<MediaRecorder, File> {
        val dir = File(context.filesDir, "voiceovers").apply { mkdirs() }
        val file = File(dir, "voice_${UUID.randomUUID().toString().take(8)}.m4a")
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        recorder.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(128_000)
            setAudioSamplingRate(44_100)
            setOutputFile(file.absolutePath)
            prepare()
        }
        return recorder to file
    }

    suspend fun synthesizeTtsToWav(
        context: Context,
        text: String,
        pitch: Float = 1.0f,
        speechRate: Float = 1.0f
    ): File? = suspendCancellableCoroutine { cont ->
        val outDir = File(context.filesDir, "tts_audio").apply { mkdirs() }
        val outFile = File(outDir, "tts_${UUID.randomUUID().toString().take(8)}.wav")
        var ttsRef: TextToSpeech? = null
        val utteranceId = UUID.randomUUID().toString()

        ttsRef = TextToSpeech(context.applicationContext) { status ->
            val engine = ttsRef
            if (status != TextToSpeech.SUCCESS || engine == null) {
                if (cont.isActive) cont.resume(null)
                return@TextToSpeech
            }
            engine.language = Locale.getDefault()
            engine.setPitch(pitch.coerceIn(0.5f, 1.8f))
            engine.setSpeechRate(speechRate.coerceIn(0.6f, 1.6f))
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    engine.shutdown()
                    if (cont.isActive) cont.resume(if (outFile.exists() && outFile.length() > 44L) outFile else null)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    engine.shutdown()
                    if (cont.isActive) cont.resume(null)
                }

                override fun onError(id: String?, errorCode: Int) {
                    engine.shutdown()
                    if (cont.isActive) cont.resume(null)
                }
            })
            val res = engine.synthesizeToFile(text, null, outFile, utteranceId)
            if (res != TextToSpeech.SUCCESS) {
                engine.shutdown()
                if (cont.isActive) cont.resume(null)
            }
        }
        cont.invokeOnCancellation {
            runCatching { ttsRef?.stop() }
            runCatching { ttsRef?.shutdown() }
        }
    }
}
