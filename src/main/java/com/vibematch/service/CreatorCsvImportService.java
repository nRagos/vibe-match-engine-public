package com.vibematch.service;

import com.vibematch.model.Creator;
import com.vibematch.model.InstagramAccount;
import com.vibematch.model.SocialMediaAccount;
import com.vibematch.model.TiktokAccount;
import com.vibematch.model.YoutubeAccount;
import com.vibematch.repository.CreatorRepository;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class CreatorCsvImportService {

    private static final Pattern PLATFORM_PATTERN =
            Pattern.compile("(?i)^\\s*(instagram|tiktok|youtube)\\s+(@?[\\w.\\-]+)\\s*(?:\\(([^)]*)\\))?.*$");

    private final CreatorRepository creatorRepository;

    public CreatorCsvImportService(CreatorRepository creatorRepository) {
        this.creatorRepository = creatorRepository;
    }

    public Creator importCreator(MultipartFile csvFile) {
        if (csvFile == null || csvFile.isEmpty()) {
            throw new IllegalArgumentException("Creator CSV is empty");
        }

        Map<String, String> row = firstRow(csvFile);
        String name = value(row, "name", "creatorname", "fullname", "handle");
        if (name.isBlank()) {
            throw new IllegalArgumentException("Creator CSV must include a Name column");
        }

        Creator creator = resolveCreator(row, name).orElseGet(() -> {
            Creator created = Creator.builder()
                    .name(name)
                    .createdAt(Instant.now())
                    .build();
            return created;
        });

        creator.setName(name);
        applyOptionalCreatorFields(creator, row);
        applyPlatforms(creator, value(row, "platforms", "accounts", "socialmediaaccounts"));
        creator.setUpdatedAt(Instant.now());

        return creatorRepository.save(creator);
    }

    private Optional<Creator> resolveCreator(Map<String, String> row, String name) {
        String idValue = value(row, "creatorid", "id");
        if (!idValue.isBlank()) {
            UUID creatorId = UUID.fromString(idValue);
            return creatorRepository.findByIdWithFullGraph(creatorId);
        }

        return creatorRepository.findByName(name)
                .flatMap(existing -> creatorRepository.findByIdWithFullGraph(existing.getId()));
    }

    private void applyOptionalCreatorFields(Creator creator, Map<String, String> row) {
        setIfPresent(value(row, "bio", "description"), creator::setBio);
        setIfPresent(value(row, "profileimageurl", "imageurl", "avatarurl"), creator::setProfileImageUrl);

        List<String> categories = splitList(value(row, "contentcategories", "categories", "category", "niches", "niche"));
        if (!categories.isEmpty()) {
            creator.setContentCategories(categories);
        }

        List<String> languages = splitList(value(row, "languages", "language"));
        if (!languages.isEmpty()) {
            creator.setLanguages(languages);
        }

        List<String> locations = splitList(value(row, "audiencelocations", "audiencelocation", "country", "location"));
        if (!locations.isEmpty()) {
            creator.setAudienceLocations(locations);
        }

        List<String> interests = splitList(value(row, "audienceinterests", "interests", "interest"));
        if (!interests.isEmpty()) {
            creator.setAudienceInterests(interests);
        }

        parseInteger(value(row, "audienceminage", "minage")).ifPresent(creator::setAudienceMinAge);
        parseInteger(value(row, "audiencemaxage", "maxage")).ifPresent(creator::setAudienceMaxAge);
    }

    private void applyPlatforms(Creator creator, String platformsValue) {
        List<SocialMediaAccount> accounts = parsePlatforms(platformsValue);
        if (accounts.isEmpty()) {
            return;
        }

        creator.getSocialMediaAccounts().clear();
        accounts.forEach(creator::addSocialMediaAccount);
    }

    private List<SocialMediaAccount> parsePlatforms(String platformsValue) {
        List<SocialMediaAccount> accounts = new ArrayList<>();
        if (platformsValue == null || platformsValue.isBlank()) {
            return accounts;
        }

        for (String platformEntry : platformsValue.split("\\|")) {
            Matcher matcher = PLATFORM_PATTERN.matcher(platformEntry.trim());
            if (!matcher.matches()) {
                continue;
            }

            String platform = matcher.group(1).toLowerCase(Locale.ROOT);
            String username = matcher.group(2);
            long followers = parseFollowerCount(matcher.group(3));
            SocialMediaAccount account = switch (platform) {
                case "instagram" -> new InstagramAccount(username, followers, BigDecimal.ZERO, false);
                case "tiktok" -> new TiktokAccount(username, followers, BigDecimal.ZERO, false);
                case "youtube" -> new YoutubeAccount(username, followers, BigDecimal.ZERO, false);
                default -> null;
            };

            if (account != null) {
                account.setAccountUrl(accountUrl(platform, username));
                account.setLastSyncedAt(Instant.now());
                accounts.add(account);
            }
        }

        return accounts;
    }

    private String accountUrl(String platform, String username) {
        String cleanUsername = username.startsWith("@") ? username.substring(1) : username;
        return switch (platform) {
            case "instagram" -> "https://www.instagram.com/" + cleanUsername;
            case "tiktok" -> "https://www.tiktok.com/@" + cleanUsername;
            case "youtube" -> "https://www.youtube.com/" + username;
            default -> null;
        };
    }

    private long parseFollowerCount(String value) {
        if (value == null || value.isBlank()) {
            return 0L;
        }
        String digits = value.replaceAll("[^0-9]", "");
        return digits.isBlank() ? 0L : Long.parseLong(digits);
    }

    private Map<String, String> firstRow(MultipartFile csvFile) {
        try {
            List<List<String>> rows = parseCsv(new String(csvFile.getBytes(), StandardCharsets.UTF_8));
            if (rows.size() < 2) {
                throw new IllegalArgumentException("Creator CSV must include a header row and one creator row");
            }

            List<String> headers = rows.get(0);
            List<String> values = rows.get(1);
            Map<String, String> row = new HashMap<>();
            for (int i = 0; i < headers.size(); i++) {
                String key = normalizeHeader(headers.get(i));
                String value = i < values.size() ? values.get(i).trim() : "";
                row.put(key, value);
            }
            return row;
        } catch (IOException ex) {
            throw new IllegalArgumentException("Could not read creator CSV", ex);
        }
    }

    private List<List<String>> parseCsv(String csv) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean inQuotes = false;

        for (int i = 0; i < csv.length(); i++) {
            char current = csv.charAt(i);
            if (current == '"') {
                if (inQuotes && i + 1 < csv.length() && csv.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (current == ',' && !inQuotes) {
                row.add(cell.toString());
                cell.setLength(0);
            } else if ((current == '\n' || current == '\r') && !inQuotes) {
                if (current == '\r' && i + 1 < csv.length() && csv.charAt(i + 1) == '\n') {
                    i++;
                }
                row.add(cell.toString());
                addNonEmptyRow(rows, row);
                row = new ArrayList<>();
                cell.setLength(0);
            } else {
                cell.append(current);
            }
        }

        row.add(cell.toString());
        addNonEmptyRow(rows, row);
        return rows;
    }

    private void addNonEmptyRow(List<List<String>> rows, List<String> row) {
        if (row.stream().anyMatch(value -> !value.isBlank())) {
            rows.add(row);
        }
    }

    private String normalizeHeader(String header) {
        return header == null ? "" : header.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private String value(Map<String, String> row, String... keys) {
        for (String key : keys) {
            String value = row.getOrDefault(key, "");
            if (!value.isBlank()) {
                return value.trim();
            }
        }
        return "";
    }

    private List<String> splitList(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }

        Map<String, String> deduped = new LinkedHashMap<>();
        for (String item : value.split("[|;]")) {
            String cleaned = item.trim();
            if (!cleaned.isBlank()) {
                deduped.put(cleaned.toLowerCase(Locale.ROOT), cleaned);
            }
        }
        return new ArrayList<>(deduped.values());
    }

    private Optional<Integer> parseInteger(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(Integer.parseInt(value.replaceAll("[^0-9-]", "")));
    }

    private void setIfPresent(String value, java.util.function.Consumer<String> setter) {
        if (value != null && !value.isBlank()) {
            setter.accept(value);
        }
    }
}
