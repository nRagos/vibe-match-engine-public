package com.vibematch.controller;

import com.vibematch.dto.youtube.YoutubeCommentPreparationStatus;
import com.vibematch.service.youtube.YoutubeCommentPreparationService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/youtube/short-candidates/{candidateId}/comments")
public class YoutubeCommentPreparationController {
    private final YoutubeCommentPreparationService service;

    public YoutubeCommentPreparationController(YoutubeCommentPreparationService service) { this.service = service; }

    @PostMapping("/prepare")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public YoutubeCommentPreparationStatus prepare(@PathVariable UUID candidateId) { return service.prepare(candidateId); }

    @GetMapping("/status")
    public YoutubeCommentPreparationStatus status(@PathVariable UUID candidateId) { return service.status(candidateId); }
}
