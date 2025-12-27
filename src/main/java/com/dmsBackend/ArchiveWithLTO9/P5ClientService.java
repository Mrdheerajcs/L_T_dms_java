package com.dmsBackend.ArchiveWithLTO9;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

@Service
public class P5ClientService {

    private static final Logger log =
            LoggerFactory.getLogger(P5ClientService.class);

    private static final String BASE = "http://192.168.1.50:8000";
    private static final String LOGIN_URL = "/lexxapp/login?c=2";

    private final RestTemplate restTemplate;
    private String sessionCookie;

    public P5ClientService() {
        this.restTemplate = new RestTemplate(new HttpComponentsClientHttpRequestFactory());
    }

    public synchronized void login() {

        if (sessionCookie != null) return;

        log.info("🔐 Logging into P5");

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("uname", "admin");     // replace with encrypted if needed
        body.add("upass", "admin");     // replace with encrypted if needed

        HttpEntity<?> request = new HttpEntity<>(body, headers);

        ResponseEntity<String> response =
                restTemplate.postForEntity(
                        BASE + LOGIN_URL,
                        request,
                        String.class
                );

        // Log full response
        log.info("✅ P5 login response body: {}", response.getBody());
        log.info("✅ P5 login response headers: {}", response.getHeaders());

        // Extract session cookie
        sessionCookie = response.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        log.info("✅ P5 session obtained: {}", sessionCookie);
    }


    private HttpHeaders authHeaders() {
        if (sessionCookie == null) login();
        HttpHeaders h = new HttpHeaders();
        h.add(HttpHeaders.COOKIE, sessionCookie);
        h.setContentType(MediaType.APPLICATION_JSON);
        return h;
    }

    public String createArchiveJob(String jobName, String sourcePath) {
        log.info("📦 Creating P5 archive job {}", jobName);

        String body = """
        {
          "name": "%s",
          "enabled": true,
          "autoStart": false,
          "client": "localhost",
          "directories": [{
            "path": "%s",
            "absolute": true
          }]
        }
        """.formatted(jobName, sourcePath);

        HttpEntity<String> request = new HttpEntity<>(body, authHeaders());

        ResponseEntity<Map> response =
                restTemplate.postForEntity(BASE + "/archive/job", request, Map.class);

        return response.getBody().get("id").toString();
    }

    public void startJob(String jobId) {
        log.info("▶ Starting P5 job {}", jobId);

        HttpEntity<Void> request = new HttpEntity<>(authHeaders());

        restTemplate.postForEntity(BASE + "/archive/job/" + jobId + "/start", request, Void.class);
    }

    // Scheduled login refresh every day at 13:35
    @Scheduled(cron = "0 27 14 * * *")
    public synchronized void scheduledLoginRefresh() {
        log.info("⏰ Scheduled P5 login refresh");
        sessionCookie = null;
        login();
    }

    // For testing: create & start job called "dmsLtoJob"
    @Scheduled(cron = "0 28 14 * * *") // runs every day at 13:40
    public synchronized void scheduledCreateAndStartJob() {
        log.info("📝 Scheduled creation of dmsLtoJob");

        String jobName = "dmsLtoJob";
        String sourcePath = "/path/to/source"; // replace with actual source path
        String jobId = createArchiveJob(jobName, sourcePath);
        startJob(jobId);

        log.info("✅ Job {} created and started with ID {}", jobName, jobId);
    }
}
