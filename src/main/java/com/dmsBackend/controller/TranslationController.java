package com.dmsBackend.controller;

import com.dmsBackend.entity.Translation;
import com.dmsBackend.service.TranslationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;



@RestController
@RequestMapping("/translate")
public class TranslationController {

    @Autowired
    private TranslationService service;

    @PostMapping
    public Map<String,String> translate(@RequestBody Map<String,String> req){

        String text=req.get("text");
        String target=req.get("target");

        String translated=service.translate(text,target);

        return Map.of("translatedText",translated);

    }

    @PostMapping("/saveFallback")
    public void saveFallback(@RequestBody Translation translation){
        service.saveFallback(translation);
    }

}