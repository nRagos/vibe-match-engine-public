package com.vibematch.service;

import com.vibematch.dto.CreatorPickerResponse;
import com.vibematch.dto.youtube.PagedResponse;
import com.vibematch.model.Creator;
import com.vibematch.model.YoutubeAccount;
import com.vibematch.repository.CreatorRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class CreatorQueryService {

    private final CreatorRepository creatorRepository;

    public CreatorQueryService(CreatorRepository creatorRepository) {
        this.creatorRepository = creatorRepository;
    }

    @Transactional(readOnly = true)
    public PagedResponse<CreatorPickerResponse> list(String query, int page, int size) {
        PageRequest pageRequest = PageRequest.of(
                Math.max(0, page),
                Math.max(1, Math.min(100, size)),
                Sort.by(Sort.Direction.ASC, "name"));

        Page<Creator> creators = StringUtils.hasText(query)
                ? creatorRepository.findByNameContainingIgnoreCase(query.trim(), pageRequest)
                : creatorRepository.findAll(pageRequest);

        return PagedResponse.from(creators.map(this::toResponse));
    }

    private CreatorPickerResponse toResponse(Creator creator) {
        YoutubeAccount youtubeAccount = creator.getSocialMediaAccounts().stream()
                .filter(YoutubeAccount.class::isInstance)
                .map(YoutubeAccount.class::cast)
                .findFirst()
                .orElse(null);

        return new CreatorPickerResponse(
                creator.getId(),
                creator.getName(),
                youtubeAccount == null ? null : youtubeAccount.getId(),
                youtubeAccount == null ? null : youtubeAccount.getUsername(),
                creator.getAnalysedContentCount(),
                creator.getEmotionalProfile() != null);
    }
}
