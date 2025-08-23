package com.dmsBackend.service.Impl;

import com.dmsBackend.exception.ScannerException;
import com.jacob.activeX.ActiveXComponent;
import com.jacob.com.Dispatch;
import com.jacob.com.Variant;
import org.springframework.stereotype.Service;

import java.io.File;

@Service
public class TwainScannerService implements ScannerService {

    @Override
    public File scanDocument() throws ScannerException {
        try {
            // Create WIA Device Manager
            ActiveXComponent deviceManager = new ActiveXComponent("WIA.DeviceManager");

            // Get list of devices
            Dispatch devices = deviceManager.getProperty("DeviceInfos").toDispatch();
            int deviceCount = Dispatch.get(devices, "Count").getInt();
            if (deviceCount == 0) {
                throw new ScannerException("No scanner detected on this system.");
            }

            // Use the first scanner
            Dispatch deviceInfo = Dispatch.call(devices, "Item", 1).toDispatch();
            Dispatch device = Dispatch.call(deviceInfo, "Connect").toDispatch();

            // Select the scanner’s item (flatbed/feeder)
            Dispatch items = Dispatch.get(device, "Items").toDispatch();
            Dispatch item = Dispatch.call(items, "Item", 1).toDispatch();

            // Transfer scanned image as JPEG
            Dispatch imageFile = Dispatch.call(item, "Transfer",
                    new Variant(FormatID.WiaFormatJPEG)).toDispatch();

            // Save file
            String tempPath = System.getProperty("java.io.tmpdir") + "scan.jpg";
            Dispatch.call(imageFile, "SaveFile", tempPath);

            File scannedFile = new File(tempPath);
            if (!scannedFile.exists()) {
                throw new ScannerException("Scan failed: no file generated.");
            }

            return scannedFile;

        } catch (Exception e) {
            throw new ScannerException("Scanning failed: " + e.getMessage(), e);
        }
    }

    // WIA Format constants
    private static class FormatID {
        static final String WiaFormatJPEG = "{B96B3CAE-0728-11D3-9D7B-0000F81EF32E}";
    }
}
