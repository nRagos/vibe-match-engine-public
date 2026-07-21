package com.vibematch.controller;

import com.vibematch.dto.CreatorPickerResponse;
import com.vibematch.dto.youtube.PagedResponse;
import com.vibematch.service.CreatorQueryService;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/creators")
@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:3000"})
public class CreatorController {

    private final CreatorQueryService creatorQueryService;

    public CreatorController(CreatorQueryService creatorQueryService) {
        this.creatorQueryService = creatorQueryService;
    }

    @GetMapping
    public PagedResponse<CreatorPickerResponse> listCreators(
            @RequestParam(defaultValue = "") String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return creatorQueryService.list(query, page, size);
    }
}
