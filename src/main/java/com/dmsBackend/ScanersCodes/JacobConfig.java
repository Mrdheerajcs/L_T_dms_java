package com.dmsBackend.ScanersCodes;

import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Configuration;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

@Configuration
public class JacobConfig {

    @PostConstruct
    public void init() throws Exception {
        // Load the appropriate DLL based on architecture
        String dllName = System.getProperty("os.arch").contains("64")
                ? "jacob-1.21-x64.dll"
                : "jacob-1.21-x86.dll";

        // First try loading from classpath
        try (InputStream is = getClass().getResourceAsStream("/" + dllName)) {
            if (is != null) {
                Path tempDir = Files.createTempDirectory("jacob-native");
                Path dllPath = tempDir.resolve(dllName);
                Files.copy(is, dllPath, StandardCopyOption.REPLACE_EXISTING);
                System.load(dllPath.toAbsolutePath().toString());
                return;
            }
        }

        // Fallback to direct path loading
        File dllFile = new File("lib/" + dllName);
        if (dllFile.exists()) {
            System.load(dllFile.getAbsolutePath());
        } else {
            throw new Exception(
                    "JACOB DLL loading failed. Please ensure:\n" +
                            "1. The file " + dllName + " exists in your lib/ directory\n" +
                            "2. The application has read permissions\n" +
                            "3. You're using the correct architecture (32-bit vs 64-bit)");
        }
    }
}