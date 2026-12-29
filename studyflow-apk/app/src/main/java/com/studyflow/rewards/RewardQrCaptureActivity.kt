package com.studyflow.rewards

import com.journeyapps.barcodescanner.CaptureActivity
import com.journeyapps.barcodescanner.DecoratedBarcodeView

/**
 * Study Flow QR scanner: uses a square scan window and is locked to portrait
 * by its AndroidManifest activity declaration.
 */
class RewardQrCaptureActivity : CaptureActivity() {
    override fun initializeContent(): DecoratedBarcodeView {
        setContentView(R.layout.studyflow_qr_capture)
        return findViewById(R.id.zxing_barcode_scanner)
    }
}
