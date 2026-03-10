package com.dmsBackend.service;

import com.dmsBackend.entity.Translation;
import com.dmsBackend.repository.TranslationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.net.URLEncoder;
import java.util.Map;
import java.util.Optional;

@Service
public class TranslationService {

    @Autowired
    private TranslationRepository repository;

    public String translate(String text,String lang){

        Optional<Translation> result =
                repository.findBySourceTextAndLanguageCode(text,lang);

        if(result.isPresent()){
            return result.get().getTranslatedText();
        }

        // call translation API
        String translated = callTranslationAPI(text,lang);

        Translation t = new Translation();
        t.setSourceText(text);
        t.setLanguageCode(lang);
        t.setTranslatedText(translated);

        repository.save(t);

        return translated;
    }

    private String callTranslationAPI(String text,String lang){

        try{

            String url =
                    "https://api.mymemory.translated.net/get?q="
                            + URLEncoder.encode(text,"UTF-8")
                            + "&langpair=en|" + lang;

            RestTemplate restTemplate = new RestTemplate();

            Map response = restTemplate.getForObject(url,Map.class);

            Map data = (Map) response.get("responseData");

            return (String) data.get("translatedText");

        }catch(Exception e){

            return text;
        }

    }

    public void saveFallback(Translation translation){

        Optional<Translation> existing =
                repository.findBySourceTextAndLanguageCode(
                        translation.getSourceText(),
                        translation.getLanguageCode()
                );

        if(existing.isEmpty()){
            repository.save(translation);
        }
    }

}