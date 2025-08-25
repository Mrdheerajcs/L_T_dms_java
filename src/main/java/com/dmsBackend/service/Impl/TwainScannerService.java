package com.dmsBackend.service.Impl;

import com.dmsBackend.service.ScannerService;
import com.jacob.activeX.ActiveXComponent;
import com.jacob.com.ComFailException;
import com.jacob.com.Dispatch;
import com.jacob.com.Variant;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

@Service
public class TwainScannerService implements ScannerService {

    // WIA constants we need
    // DeviceType: 1 = Scanner
    private static final int WIA_DEVICE_TYPE_SCANNER = 1;

    // Some common image format GUIDs (WIA FormatIDs)
    // JPEG  {B96B3CAE-0728-11D3-9D7B-0000F81EF32E}
    private static final String WIA_FORMAT_JPEG = "{B96B3CAE-0728-11D3-9D7B-0000F81EF32E}";
    // BMP   {B96B3CAB-0728-11D3-9D7B-0000F81EF32E}
    private static final String WIA_FORMAT_BMP = "{B96B3CAB-0728-11D3-9D7B-0000F81EF32E}";

    /**
     * Public API – scan and return a single merged PDF file in the temp folder.
     *
     * @param totalPages how many pages to attempt
     * @param scanType   oneByOne | multiple
     * @param fileName   desired pdf base name (without extension)
     */
    @Override
    public File scanToPdf(int totalPages, String scanType, String fileName) throws Exception {
        if (totalPages < 1) throw new IllegalArgumentException("totalPages must be >= 1");

        String safeBaseName = sanitizeFilename(fileName);
        List<File> scannedImages;

        if ("multiple".equalsIgnoreCase(scanType)) {
            // No UI, loop pages. Works best with ADF/feeder.
            scannedImages = scanFeederNoUI(totalPages, safeBaseName + "_p", WIA_FORMAT_JPEG);
        } else if ("oneByOne".equalsIgnoreCase(scanType)) {
            // Show UI for each page (user clicks Scan each time).
            scannedImages = new ArrayList<>();
            for (int i = 1; i <= totalPages; i++) {
                File f = scanSingleWithUI(
                        safeBaseName + "_p" + i + ".jpg",
                        WIA_FORMAT_JPEG
                );
                scannedImages.add(f);
            }
        } else {
            throw new IllegalArgumentException("Invalid scanType: " + scanType);
        }

        // Build PDF
        File pdfFile = new File(System.getProperty("java.io.tmpdir"),
                safeBaseName + ".pdf");
        createPdfFromImages(scannedImages, pdfFile);

        // (optional) clean up temp images
        for (File f : scannedImages) {
            try { Files.deleteIfExists(f.toPath()); } catch (Exception ignore) {}
        }

        return pdfFile;
    }

    /**
     * Scan a single page while showing the Windows/WIA scan UI.
     */
    private File scanSingleWithUI(String targetFileName, String formatGuid) throws Exception {
        ActiveXComponent wia = new ActiveXComponent("WIA.CommonDialog");

        // ShowAcquireImage params (WIA 2.0):
        // DeviceType, Intent, Bias, FormatID, AlwaysSelectDevice, UseCommonUI, CancelError
        Dispatch image = Dispatch.call(
                wia, "ShowAcquireImage",
                new Variant(WIA_DEVICE_TYPE_SCANNER), // DeviceType = Scanner
                new Variant(0),                        // Intent = Unspecified
                new Variant(0),                        // Bias
                new Variant(formatGuid),               // FormatID
                new Variant(false),                    // AlwaysSelectDevice
                new Variant(true),                     // UseCommonUI (show UI)
                new Variant(true)                      // CancelError (throw on cancel)
        ).toDispatch();

        File out = new File(System.getProperty("java.io.tmpdir"), targetFileName);
        if (out.exists()) out.delete();
        Dispatch.call(image, "SaveFile", out.getAbsolutePath());
        return out;
    }

    /**
     * Scan multiple pages from ADF without showing popup per page.
     * Uses ShowSelectDevice once, then transfers pages until feeder empty.
     */
    private List<File> scanFeederNoUI(int totalPages, String basePrefix, String formatGuid) throws Exception {
        List<File> files = new ArrayList<>();

        // Create CommonDialog
        ActiveXComponent wia = new ActiveXComponent("WIA.CommonDialog");

        // Show device selection dialog ONCE
        Dispatch device = wia.invoke("ShowSelectDevice").toDispatch();
        if (device == null) {
            throw new IllegalStateException("No scanner device selected.");
        }

        // Get Items collection from scanner
        Dispatch items = Dispatch.get(device, "Items").toDispatch();

        for (int i = 1; i <= totalPages; i++) {
            try {
                // Transfer one page from feeder
                Dispatch item = Dispatch.call(items, "Item", new Variant(1)).toDispatch();
                Dispatch imageFile = Dispatch.call(item, "Transfer", formatGuid).toDispatch();

                File out = new File(System.getProperty("java.io.tmpdir"), basePrefix + i + ".jpg");
                if (out.exists()) out.delete();
                Dispatch.call(imageFile, "SaveFile", out.getAbsolutePath());

                files.add(out);
            } catch (ComFailException e) {
                // Feeder is empty or no more pages
                break;
            }
        }

        if (files.isEmpty()) {
            throw new IllegalStateException("No pages scanned (feeder empty?).");
        }

        return files;
    }

    /**
     * Build a single PDF from a list of image files.
     */
    private void createPdfFromImages(List<File> images, File outputPdf) throws Exception {
        try (PDDocument doc = new PDDocument()) {
            for (File imgFile : images) {
                BufferedImage bimg = ImageIO.read(imgFile);

                // Page size same as image pixels (points). For 1:1, we use raw width/height.
                PDPage page = new PDPage(new PDRectangle(bimg.getWidth(), bimg.getHeight()));
                doc.addPage(page);

                PDImageXObject pdImage = LosslessFactory.createFromImage(doc, bimg);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.drawImage(pdImage, 0, 0, bimg.getWidth(), bimg.getHeight());
                }
            }
            if (outputPdf.exists()) outputPdf.delete();
            doc.save(outputPdf);
        }
    }

    private String sanitizeFilename(String name) {
        String n = (name == null || name.isBlank()) ? "scanned_output" : name.trim();
        n = n.replaceAll("[\\\\/:*?\"<>|]", "_");
        if (n.length() > 120) n = n.substring(0, 120);
        return n;
    }
}
