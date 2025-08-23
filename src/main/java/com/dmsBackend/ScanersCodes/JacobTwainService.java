package com.dmsBackend.ScanersCodes;

import com.jacob.activeX.ActiveXComponent;
import com.jacob.com.ComFailException;
import com.jacob.com.Dispatch;
import com.jacob.com.Variant;
import com.dmsBackend.exception.ScannerException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

@Service
public class JacobTwainService {

    private static final String[] TWAIN_PROGIDS = {
            "Twain.TwainCtrl.1",
            "Twain.TwainCtrl",
            "Twain32.TwainCtrl.1",
            "Twain32.TwainCtrl"
    };

    @Value("${scanner.fallback.command:}")
    private String fallbackCommand;

    public File scanDocument() throws ScannerException {
        // First try JACOB/TWAIN
        try {
            return scanWithJacob();
        } catch (ScannerException e) {
            if (!fallbackCommand.isEmpty()) {
                return scanWithFallback();
            }
            throw e;
        }
    }

    private File scanWithJacob() throws ScannerException {
        ActiveXComponent twain = null;
        Exception lastError = null;

        // Try all known TWAIN progIDs
        for (String progId : TWAIN_PROGIDS) {
            try {
                twain = new ActiveXComponent(progId);
                break;
            } catch (ComFailException e) {
                lastError = e;
            }
        }

        if (twain == null) {
            throw new ScannerException("No TWAIN component found. Last error: " +
                    (lastError != null ? lastError.getMessage() : "Unknown"));
        }

        try {
            Dispatch.call(twain, "Init", new Variant(0), new Variant(true));
            Dispatch.call(twain, "SelectSource");
            Dispatch.call(twain, "Acquire", new Variant(0), new Variant(true));

            File output = File.createTempFile("scan_", ".bmp");
            Dispatch.call(twain, "SaveAs", new Variant(output.getAbsolutePath()));

            return convertToJpg(output);
        } catch (Exception e) {
            throw new ScannerException("TWAIN scanning failed", e);
        } finally {
            if (twain != null) {
                try {
                    Dispatch.call(twain, "Uninit");
                } catch (Exception e) {
                    // Ignore cleanup errors
                }
            }
        }
    }

    private File scanWithFallback() throws ScannerException {
        try {
            Process process = Runtime.getRuntime().exec(fallbackCommand);
            int exitCode = process.waitFor();

            if (exitCode != 0) {
                throw new ScannerException("Fallback command failed with code " + exitCode);
            }

            File output = new File("scan.jpg");
            File tempFile = File.createTempFile("scan_", ".jpg");
            Files.move(output.toPath(), tempFile.toPath());
            return tempFile;
        } catch (Exception e) {
            throw new ScannerException("Fallback scanning failed", e);
        }
    }

    private File convertToJpg(File bmpFile) throws ScannerException {
        try {
            File jpgFile = File.createTempFile("scan_", ".jpg");
            Files.move(bmpFile.toPath(), jpgFile.toPath());
            return jpgFile;
        } catch (IOException e) {
            throw new ScannerException("Image conversion failed", e);
        }
    }
}