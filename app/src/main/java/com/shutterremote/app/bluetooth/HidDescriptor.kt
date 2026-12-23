package com.shutterremote.app.bluetooth

/**
 * USB HID Report Descriptor for a Bluetooth Consumer Control remote.
 *
 * Uses Usage Page 0x0C (Consumer Devices) with Volume Increment (0xE9)
 * and Volume Decrement (0xEA). Native camera apps on both Android and iOS
 * treat Volume Up as the camera shutter trigger (photo capture / video start-stop)
 * without hiding the host device's on-screen keyboard.
 */
object HidDescriptor {
    const val REPORT_ID_CONSUMER: Int = 1

    const val MASK_RELEASE: Byte = 0x00
    const val MASK_VOLUME_UP: Byte = 0x01
    const val MASK_VOLUME_DOWN: Byte = 0x02

    val CONSUMER_CONTROL_DESCRIPTOR: ByteArray = byteArrayOf(
        0x05.toByte(), 0x0C.toByte(), // Usage Page (Consumer Devices)
        0x09.toByte(), 0x01.toByte(), // Usage (Consumer Control)
        0xA1.toByte(), 0x01.toByte(), // Collection (Application)
        0x85.toByte(), REPORT_ID_CONSUMER.toByte(), // Report ID (1)
        0x15.toByte(), 0x00.toByte(), // Logical Minimum (0)
        0x25.toByte(), 0x01.toByte(), // Logical Maximum (1)
        0x75.toByte(), 0x01.toByte(), // Report Size (1 bit)
        0x95.toByte(), 0x02.toByte(), // Report Count (2)
        0x09.toByte(), 0xE9.toByte(), // Usage (Volume Increment) -> bit 0
        0x09.toByte(), 0xEA.toByte(), // Usage (Volume Decrement) -> bit 1
        0x81.toByte(), 0x02.toByte(), // Input (Data, Variable, Absolute)
        0x75.toByte(), 0x06.toByte(), // Report Size (6 bits padding)
        0x95.toByte(), 0x01.toByte(), // Report Count (1)
        0x81.toByte(), 0x03.toByte(), // Input (Constant, Variable, Absolute)
        0xC0.toByte()                 // End Collection
    )
}
