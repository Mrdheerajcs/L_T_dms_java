package com.dmsBackend.license.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.Enumeration;
import java.util.stream.Collectors;

@Service
public class HardwareFingerprintService {

    private static final Logger log = LoggerFactory.getLogger(HardwareFingerprintService.class);

    private volatile String cachedFingerprint = null;

    /**
     * Returns a 64-char SHA-256 hex string that uniquely identifies this server.
     * Combines: primary MAC + CPU serial + disk serial + hostname.
     */
    public String getHardwareId() {
        if (cachedFingerprint != null) return cachedFingerprint;

        try {
            String mac = getPrimaryMac();
            String cpu = getCpuSerial();
            String disk = getDiskSerial();
            String hostname = getHostname();

            String raw = mac + "|" + cpu + "|" + disk + "|" + hostname;
            String hash = sha256Hex(raw);
            cachedFingerprint = hash;

            log.info("Hardware fingerprint computed | mac={} cpu={} disk={} host={} hash={}",
                    mask(mac), mask(cpu), mask(disk), hostname, hash);

            return hash;
        } catch (Exception e) {
            log.error("Hardware fingerprint failed: {}", e.getMessage(), e);
            throw new RuntimeException("Unable to compute hardware fingerprint", e);
        }
    }

    // ─────────── Primary MAC ───────────
    private String getPrimaryMac() throws Exception {
        Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
        for (NetworkInterface ni : Collections.list(ifaces)) {
            if (ni.isLoopback() || ni.isVirtual() || !ni.isUp()) continue;
            byte[] macBytes = ni.getHardwareAddress();
            if (macBytes == null || macBytes.length == 0) continue;
            StringBuilder sb = new StringBuilder();
            for (byte b : macBytes) sb.append(String.format("%02X", b));
            return sb.toString();
        }
        return "NO_MAC";
    }

    // ─────────── CPU Serial ───────────
    private String getCpuSerial() {
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("win")) {
            // wmic cpu get ProcessorId
            String out = runCommand("wmic cpu get ProcessorId");
            return parseFirstLine(out);
        } else if (os.contains("nix") || os.contains("nux")) {
            // dmidecode -s processor-id (needs root) OR /proc/cpuinfo serial
            String serial = readFile("/proc/cpuinfo", "Serial");
            if (serial != null) return serial;
            // fallback: model name
            return readFile("/proc/cpuinfo", "model name");
        }
        return "NO_CPU";
    }

    // ─────────── Disk Serial ───────────
    private String getDiskSerial() {
        String os = System.getProperty("os.name").toLowerCase();
        try {
            if (os.contains("win")) {
                // C: drive serial
                String out = runCommand("wmic diskdrive get SerialNumber");
                return parseFirstLine(out);
            } else if (os.contains("nix") || os.contains("nux")) {
                String out = runCommand("lsblk -dno SERIAL /dev/sda");
                if (out != null && !out.isBlank()) return out.trim();
                String blkid = runCommand("blkid -s UUID -o value $(df / | tail -1 | awk '{print $1}')");
                return blkid != null ? blkid.trim() : "NO_DISK";
            }
        } catch (Exception e) {
            log.warn("Disk serial failed: {}", e.getMessage());
        }
        return "NO_DISK";
    }

    private String getHostname() {
        try {
            return java.net.InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "NO_HOST";
        }
    }

    // ─────────── Helpers ───────────
    private String runCommand(String cmd) {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"cmd.exe", "/c", cmd});
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                return r.lines().collect(Collectors.joining("\n"));
            }
        } catch (Exception e) {
            try {
                Process p = Runtime.getRuntime().exec(new String[]{"sh", "-c", cmd});
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                    return r.lines().collect(Collectors.joining("\n"));
                }
            } catch (Exception e2) {
                return "";
            }
        }
    }

    private String parseFirstLine(String out) {
        if (out == null) return "NO_VALUE";
        // wmic output: header line + value line + blank line
        String[] lines = out.split("\\R");
        for (String line : lines) {
            String t = line.trim();
            if (!t.isEmpty() && !t.equalsIgnoreCase("ProcessorId")
                    && !t.equalsIgnoreCase("SerialNumber")) {
                return t;
            }
        }
        return "NO_VALUE";
    }

    private String readFile(String path, String key) {
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(new java.io.FileInputStream(path), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.toLowerCase().startsWith(key.toLowerCase())) {
                    int idx = line.indexOf(':');
                    if (idx > 0) return line.substring(idx + 1).trim();
                }
            }
        } catch (Exception e) {
            log.warn("Read {} failed: {}", path, e.getMessage());
        }
        return null;
    }

    private String sha256Hex(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : hash) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private String mask(String s) {
        if (s == null || s.length() <= 4) return "***";
        return s.substring(0, 2) + "***" + s.substring(s.length() - 2);
    }
}