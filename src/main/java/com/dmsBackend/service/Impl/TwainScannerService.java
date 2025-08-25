package com.dmsBackend.service.Impl;

import com.dmsBackend.exception.ScannerException;
import com.dmsBackend.service.ScannerService;
import com.jacob.activeX.ActiveXComponent;
import com.jacob.com.Dispatch;
import com.jacob.com.Variant;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.UUID;

@Service
public class TwainScannerService implements ScannerService {

    @Override
    public File scanDocument() throws ScannerException {
        try {
            // Create WIA Device Manager
            ActiveXComponent deviceManager = new ActiveXComponent("WIA.DeviceManager");

            // Get first available scanner
            Dispatch devices = deviceManager.getProperty("DeviceInfos").toDispatch();
            int deviceCount = Dispatch.get(devices, "Count").getInt();
            if (deviceCount == 0) {
                throw new ScannerException("No scanner detected.");
            }

            // Pick first scanner
            Dispatch deviceInfo = Dispatch.call(devices, "Item", 1).toDispatch();
            Dispatch device = Dispatch.call(deviceInfo, "Connect").toDispatch();

            // Select first scan item (flatbed)
            Dispatch items = Dispatch.get(device, "Items").toDispatch();
            Dispatch item = Dispatch.call(items, "Item", 1).toDispatch();

            // Transfer image as JPEG
            Dispatch imageFile = Dispatch.call(item, "Transfer",
                    new Variant(FormatID.WiaFormatJPEG)).toDispatch();

            // Save scanned image with unique name
            String uniqueFileName = "scan_" + UUID.randomUUID() + ".jpg";
            String filePath = System.getProperty("java.io.tmpdir") + File.separator + uniqueFileName;

            Dispatch.call(imageFile, "SaveFile", filePath);

            File scannedFile = new File(filePath);
            if (!scannedFile.exists()) {
                throw new ScannerException("Scanning failed: output file not created.");
            }

            return scannedFile;

        } catch (Exception e) {
            throw new ScannerException("Scanning failed: " + e.getMessage(), e);
        }
    }

    // Format constant
    private static class FormatID {
        static final String WiaFormatJPEG = "{B96B3CAE-0728-11D3-9D7B-0000F81EF32E}";
    }
}
