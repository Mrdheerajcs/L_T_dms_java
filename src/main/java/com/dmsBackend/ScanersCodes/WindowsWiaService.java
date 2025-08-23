package com.dmsBackend.ScanersCodes;


import com.dmsBackend.exception.ScannerException;
import com.jacob.activeX.ActiveXComponent;
import com.jacob.com.Dispatch;
import com.jacob.com.Variant;
import org.springframework.stereotype.Service;

import java.io.File;

@Service
public class WindowsWiaService {

    public File scanDocument() throws ScannerException {
        ActiveXComponent wia = null;
        try {
            // Initialize WIA CommonDialog
            wia = new ActiveXComponent("WIA.CommonDialog");

            // Show scanner selection dialog (can skip if you want default)
            Dispatch device = Dispatch.call(wia, "ShowSelectDevice").toDispatch();
            if (device == null) {
                throw new ScannerException("No scanner selected or available");
            }

            // Acquire image from scanner
            Dispatch image = Dispatch.call(wia, "ShowAcquireImage",
                    new Variant(1), // scanner type = 1 (WIA_DEVICE_TYPE.ScannerDeviceType)
                    new Variant(0), // format ID (0 = default)
                    new Variant(0), // intent (0 = none)
                    new Variant(0), // bias (0 = none)
                    new Variant(0), // alwaysSelectDevice = false
                    new Variant(true), // Use UI
                    new Variant(true)  // Cancel error
            ).toDispatch();

            if (image == null) {
                throw new ScannerException("No image captured from scanner");
            }

            // Save scanned image to a file (JPG)
            File outputFile = File.createTempFile("scan_", ".jpg");
            Dispatch.call(image, "SaveFile", outputFile.getAbsolutePath());

            return outputFile;
        } catch (Exception e) {
            throw new ScannerException("WIA scanning failed: " + e.getMessage(), e);
        } finally {
            if (wia != null) {
                wia.safeRelease();
            }
        }
    }
}
