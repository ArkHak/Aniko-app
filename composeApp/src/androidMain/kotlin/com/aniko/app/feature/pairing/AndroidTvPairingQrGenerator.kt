package com.aniko.app.feature.pairing

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** ZXing создаёт только матрицу; URI не попадает в Bitmap contentDescription или журнал. */
class AndroidTvPairingQrGenerator : TvPairingQrGenerator {
    override fun generate(content: String): QrCodeMatrix {
        val matrix =
            QRCodeWriter().encode(
                content,
                BarcodeFormat.QR_CODE,
                0,
                0,
                mapOf(
                    EncodeHintType.CHARACTER_SET to Charsets.UTF_8.name(),
                    EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                    EncodeHintType.MARGIN to QUIET_ZONE_MODULES,
                ),
            )
        return QrCodeMatrix(
            size = matrix.width,
            cells =
                buildList {
                    for (y in 0 until matrix.height) {
                        for (x in 0 until matrix.width) add(matrix[x, y])
                    }
                },
        )
    }

    private companion object {
        const val QUIET_ZONE_MODULES = 4
    }
}
