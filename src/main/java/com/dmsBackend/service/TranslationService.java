package com.dmsBackend.service;

import com.dmsBackend.entity.Translation;
import com.dmsBackend.repository.TranslationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class TranslationService {

    @Autowired
    private TranslationRepository repository;

    public String translate(String text, String lang) {
        System.out.println("🔵 [BACKEND] translate called: text='" + text + "' lang='" + lang + "'");

        Optional<Translation> result =
                repository.findBySourceTextAndLanguageCode(text, lang);

        System.out.println("🔵 [BACKEND] DB result present: " + result.isPresent());

        if (result.isPresent()) {
            String stored = result.get().getTranslatedText();
            System.out.println("🔵 [BACKEND] Stored value: '" + stored + "'");

            if (stored != null && !stored.trim().isEmpty()) {
                try {
                    String decoded = URLDecoder.decode(stored, "UTF-8");
                    System.out.println("✅ [BACKEND] Returning decoded: '" + decoded + "'");
                    return decoded;
                } catch (Exception e) {
                    System.out.println("⚠️ [BACKEND] Decode failed, returning raw: '" + stored + "'");
                    return stored;
                }
            } else {
                System.out.println("❌ [BACKEND] Stored value is empty!");
            }
        } else {
            System.out.println("❌ [BACKEND] NOT FOUND in DB");
        }

        System.out.println("🌐 [BACKEND] Calling external API...");
        String translated = callTranslationAPI(text, lang);
        System.out.println("🌐 [BACKEND] API result: '" + translated + "'");

        if (translated != null
                && !translated.trim().isEmpty()
                && !translated.equalsIgnoreCase(text)) {

            Translation t = result.isPresent() ? result.get() : new Translation();
            t.setSourceText(text);
            t.setLanguageCode(lang);
            t.setTranslatedText(translated);
            repository.save(t);
            System.out.println("💾 [BACKEND] Saved to DB: '" + translated + "'");
            return translated;
        }

        System.out.println("❌ [BACKEND] Returning null for: '" + text + "'");
        return null;
    }

    private String callTranslationAPI(String text, String lang) {
        try {
            String url = "https://api.mymemory.translated.net/get?q="
                    + URLEncoder.encode(text, "UTF-8")
                    + "&langpair=en|" + lang;

            RestTemplate restTemplate = new RestTemplate();
            Map response = restTemplate.getForObject(url, Map.class);
            Map data = (Map) response.get("responseData");
            String translated = (String) data.get("translatedText");

            if (translated == null || translated.trim().isEmpty()) {
                return null;
            }

            return URLDecoder.decode(translated, "UTF-8");

        } catch (Exception e) {
            return null;
        }
    }

    public void saveFallback(Translation translation) {
        if (translation.getTranslatedText() == null
                || translation.getTranslatedText().trim().isEmpty()) {
            return;
        }

        Optional<Translation> existing =
                repository.findBySourceTextAndLanguageCode(
                        translation.getSourceText(),
                        translation.getLanguageCode());

        if (existing.isEmpty()) {
            repository.save(translation);
        }
    }


    public Map<String, String> getAllTranslations(String languageCode) {
        List<Translation> all = repository.findAllByLanguageCode(languageCode);

        Map<String, String> map = new LinkedHashMap<>();
        for (Translation t : all) {
            if (t.getTranslatedText() != null
                    && !t.getTranslatedText().trim().isEmpty()
                    && !t.getTranslatedText().equalsIgnoreCase(t.getSourceText())) {
                try {
                    String decoded = URLDecoder.decode(t.getTranslatedText(), "UTF-8");
                    map.put(t.getSourceText(), decoded);
                } catch (Exception e) {
                    map.put(t.getSourceText(), t.getTranslatedText());
                }
            }
        }
        return map;
    }

}