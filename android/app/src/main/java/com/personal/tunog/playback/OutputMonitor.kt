package com.personal.tunog.playback

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothCodecConfig
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where the music is going right now. */
sealed interface Output {
    /** The player's own headphone jack / line out or speaker: HiBy's direct path applies. */
    data object BuiltIn : Output

    /** A USB DAC: Android's mixer feeds it, so not HiBy's direct path. */
    data class Usb(val name: String) : Output

    /**
     * Bluetooth headphones. [codec] is null when we may not read it (no "Nearby devices"
     * permission) or Android didn't say.
     */
    data class Bluetooth(
        val name: String,
        val codec: String? = null,
        val sampleRate: Int = 0,
        val bits: Int = 0,
        /** LDAC only: the bitrate setting, e.g. "990 kbps" or "Adaptive". */
        val ldacQuality: String? = null,
        val canReadCodec: Boolean = true,
    ) : Output {
        val label: String
            get() = buildList {
                add("Bluetooth")
                codec?.let { add(it) }
                if (sampleRate > 0) add(if (bits > 0) "%s kHz/%d-bit".format(khz(sampleRate), bits) else "${khz(sampleRate)} kHz")
                ldacQuality?.let { add(it) }
            }.joinToString(" · ")
    }
}

private fun khz(hz: Int) = if (hz % 1000 == 0) "${hz / 1000}" else "%.1f".format(hz / 1000f)

/**
 * Keeps [output] up to date: which device media plays to and, for Bluetooth, the codec in
 * use (LDAC, aptX HD, AAC…), its sample rate and LDAC's bitrate setting.
 */
class OutputMonitor(private val context: Context) {
    private val am = context.getSystemService(AudioManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var a2dp: BluetoothA2dp? = null

    private val _output = MutableStateFlow<Output>(Output.BuiltIn)
    val output: StateFlow<Output> = _output.asStateFlow()

    private val media = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()

    init {
        am.registerAudioDeviceCallback(object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = refreshSoon()
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = refreshSoon()
        }, handler)
        connectProxy()
        // the codec can change while connected (e.g. switched in Developer options)
        val filter = IntentFilter().apply {
            addAction("android.bluetooth.a2dp.profile.action.CODEC_CONFIG_CHANGED")
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
        }
        context.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) = refreshSoon()
        }, filter, Context.RECEIVER_EXPORTED)
        refresh()
        android.util.Log.i("Output", "codec api available=${codecApiAvailable()} output=${_output.value}")
    }

    private val canConnect get() =
        context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    private fun connectProxy() {
        if (a2dp != null || !canConnect) return
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return
        adapter.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) { a2dp = proxy as BluetoothA2dp; refresh() }
            override fun onServiceDisconnected(profile: Int) { a2dp = null }
        }, BluetoothProfile.A2DP)
    }

    /** Call after the "Nearby devices" permission is granted. */
    fun permissionChanged() { connectProxy(); refresh() }

    private val refreshTask = Runnable { refresh() }
    private fun refreshSoon() { handler.removeCallbacks(refreshTask); handler.postDelayed(refreshTask, 400) }

    @SuppressLint("MissingPermission")
    fun refresh() {
        val dev = runCatching {
            if (Build.VERSION.SDK_INT >= 33) am.getAudioDevicesForAttributes(media).firstOrNull()
            else am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
        }.getOrNull()
        _output.value = when (dev?.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_BLE_BROADCAST ->
                bluetooth(dev)
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY ->
                Output.Usb(dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB DAC")
            else -> Output.BuiltIn
        }
    }

    /**
     * BluetoothA2dp.getCodecStatus is a system API (the classes it returns are public), so it's
     * reached by name; null if Android won't let a normal app call it.
     */
    private fun codecConfigOf(proxy: BluetoothA2dp, device: android.bluetooth.BluetoothDevice): BluetoothCodecConfig? =
        runCatching {
            val m = BluetoothA2dp::class.java.getMethod("getCodecStatus", android.bluetooth.BluetoothDevice::class.java)
            (m.invoke(proxy, device) as? android.bluetooth.BluetoothCodecStatus)?.codecConfig
        }.onFailure { android.util.Log.w("Output", "codec status unavailable: $it") }.getOrNull()

    /** For checking on a device: can this app see codec details at all? */
    fun codecApiAvailable(): Boolean = runCatching {
        BluetoothA2dp::class.java.getMethod("getCodecStatus", android.bluetooth.BluetoothDevice::class.java); true
    }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    private fun bluetooth(dev: AudioDeviceInfo): Output.Bluetooth {
        val name = dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth"
        if (!canConnect) return Output.Bluetooth(name, canReadCodec = false)
        val proxy = a2dp ?: run { connectProxy(); return Output.Bluetooth(name) }
        if (dev.type != AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || Build.VERSION.SDK_INT < 33) return Output.Bluetooth(name, codec = if (dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) null else "LE Audio")
        val bt = runCatching {
            proxy.connectedDevices.firstOrNull { it.address.equals(dev.address, ignoreCase = true) } ?: proxy.connectedDevices.firstOrNull()
        }.getOrNull() ?: return Output.Bluetooth(name)
        val cfg = codecConfigOf(proxy, bt) ?: return Output.Bluetooth(name)
        val codec = when (cfg.codecType) {
            BluetoothCodecConfig.SOURCE_CODEC_TYPE_SBC -> "SBC"
            BluetoothCodecConfig.SOURCE_CODEC_TYPE_AAC -> "AAC"
            BluetoothCodecConfig.SOURCE_CODEC_TYPE_APTX -> "aptX"
            BluetoothCodecConfig.SOURCE_CODEC_TYPE_APTX_HD -> "aptX HD"
            BluetoothCodecConfig.SOURCE_CODEC_TYPE_LDAC -> "LDAC"
            BluetoothCodecConfig.SOURCE_CODEC_TYPE_LC3 -> "LC3"
            6 -> "Opus"
            else -> null
        }
        val rate = when (cfg.sampleRate) {
            BluetoothCodecConfig.SAMPLE_RATE_44100 -> 44_100
            BluetoothCodecConfig.SAMPLE_RATE_48000 -> 48_000
            BluetoothCodecConfig.SAMPLE_RATE_88200 -> 88_200
            BluetoothCodecConfig.SAMPLE_RATE_96000 -> 96_000
            BluetoothCodecConfig.SAMPLE_RATE_176400 -> 176_400
            BluetoothCodecConfig.SAMPLE_RATE_192000 -> 192_000
            else -> 0
        }
        val bits = when (cfg.bitsPerSample) {
            BluetoothCodecConfig.BITS_PER_SAMPLE_16 -> 16
            BluetoothCodecConfig.BITS_PER_SAMPLE_24 -> 24
            BluetoothCodecConfig.BITS_PER_SAMPLE_32 -> 32
            else -> 0
        }
        // LDAC keeps its bitrate setting in "codec specific 1"
        val ldac = if (cfg.codecType == BluetoothCodecConfig.SOURCE_CODEC_TYPE_LDAC) when (cfg.codecSpecific1) {
            1000L -> "990 kbps"
            1001L -> "660 kbps"
            1002L -> "330 kbps"
            else -> "Adaptive bitrate"
        } else null
        return Output.Bluetooth(name, codec, rate, bits, ldac)
    }
}
