package com.housevalue.service;

import com.housevalue.config.HouseValueProperties;
import com.housevalue.domain.AptComplex;
import com.housevalue.domain.AptRentHistory;
import com.housevalue.domain.AptTradeHistory;
import com.housevalue.repository.AptAreaScoreRepository;
import com.housevalue.repository.AptComplexRepository;
import com.housevalue.repository.AptRentHistoryRepository;
import com.housevalue.repository.AptTradeHistoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class PublicApiSyncService {

    private final RestClient restClient;
    private final HouseValueProperties props;
    private final AptComplexRepository complexRepository;
    private final AptTradeHistoryRepository tradeRepository;
    private final AptRentHistoryRepository rentRepository;
    private final AptAreaScoreRepository scoreRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public SyncResult syncAptTrades(String sggCd, String dealYmd) {
        String serviceKey = props.getPublicApi().getServiceKey();
        if (serviceKey == null || serviceKey.isBlank()) {
            throw new IllegalStateException("PUBLIC_API_SERVICE_KEY 환경변수가 설정되지 않았습니다.");
        }

        URI uri = UriComponentsBuilder.fromUriString(props.getPublicApi().getEndpoints().getAptTrade())
                .queryParam("serviceKey", serviceKey)
                .queryParam("LAWD_CD", sggCd)
                .queryParam("DEAL_YMD", dealYmd)
                .queryParam("pageNo", 1)
                .queryParam("numOfRows", 1000)
                .build(true)
                .toUri();

        String xml = restClient.get().uri(uri).retrieve().body(String.class);
        if (xml == null || xml.isBlank()) {
            return new SyncResult(0, 0, "응답이 비어 있습니다.");
        }

        int inserted = 0;
        int skipped = 0;

        try {
            Document doc = parseXml(xml);
            NodeList items = doc.getElementsByTagName("item");

            for (int i = 0; i < items.getLength(); i++) {
                Element el = (Element) items.item(i);

                String cdealType = text(el, "cdealType");
                boolean isCanceled = !cdealType.isBlank();

                String aptSeq = text(el, "aptSeq");
                String aptNm = text(el, "aptNm");
                String umdNm = text(el, "umdNm");
                String jibun = text(el, "jibun");
                String roadNm = text(el, "roadNm");
                String roadBonbun = text(el, "roadNmBonbun").replaceFirst("^0+", "");
                String roadBubun = text(el, "roadNmBubun").replaceFirst("^0+", "");
                String roadAddr = roadNm.isBlank() ? null
                        : (roadBubun.isBlank() ? roadNm + " " + roadBonbun : roadNm + " " + roadBonbun + "-" + roadBubun);

                if (aptSeq.isBlank()) {
                    aptSeq = sggCd + "-" + umdNm + "-" + aptNm;
                }

                final String finalAptSeq = aptSeq;
                final Short buildYear = parseShort(text(el, "buildYear"));

                AptComplex complex = complexRepository.findByAptSeq(finalAptSeq)
                        .orElseGet(() -> complexRepository.save(AptComplex.builder()
                                .aptSeq(finalAptSeq)
                                .aptName(aptNm)
                                .sggCd(sggCd)
                                .umdNm(umdNm)
                                .jibun(jibun)
                                .roadAddress(roadAddr)
                                .buildYear(buildYear)
                                .build()));

                String dealAmountStr = text(el, "dealAmount").replace(",", "").trim();
                String excluUseArStr = text(el, "excluUseAr").trim();
                String dealYear = text(el, "dealYear").trim();
                String dealMonth = text(el, "dealMonth").trim();
                String dealDay = text(el, "dealDay").trim();
                String floorStr = text(el, "floor").trim();
                String dealingGbn = text(el, "dealingGbn").trim();

                if (dealAmountStr.isBlank() || excluUseArStr.isBlank() || dealYear.isBlank()) {
                    skipped++;
                    continue;
                }

                long dealAmount = Long.parseLong(dealAmountStr);
                BigDecimal excluUseAr = new BigDecimal(excluUseArStr);
                short areaType = toAreaBucket(excluUseAr.doubleValue());
                LocalDate dealDate = LocalDate.of(
                        Integer.parseInt(dealYear),
                        Integer.parseInt(dealMonth),
                        Integer.parseInt(dealDay)
                );
                Short floor = parseShort(floorStr);

                String rawHash = sha256(String.join("|",
                        "TRADE", finalAptSeq, excluUseArStr, dealAmountStr, dealDate.toString(), floorStr, dealingGbn));

                if (tradeRepository.existsByRawHash(rawHash)) {
                    skipped++;
                    continue;
                }

                tradeRepository.save(AptTradeHistory.builder()
                        .complexId(complex.getId())
                        .excluUseAr(excluUseAr)
                        .areaType(areaType)
                        .dealAmount(dealAmount)
                        .dealDate(dealDate)
                        .floor(floor)
                        .dealingGbn(dealingGbn)
                        .isCanceled(isCanceled)
                        .rawHash(rawHash)
                        .build());
                inserted++;
            }
        } catch (Exception e) {
            log.error("Failed to sync apt trades for sggCd={}, dealYmd={}", sggCd, dealYmd, e);
            throw new RuntimeException("매매 실거래가 XML 파싱 실패: " + e.getMessage(), e);
        }

        return new SyncResult(inserted, skipped, "매매 실거래가 적재 완료");
    }

    @Transactional
    public SyncResult syncAptSilvTrades(String sggCd, String dealYmd) {
        String serviceKey = props.getPublicApi().getServiceKey();
        if (serviceKey == null || serviceKey.isBlank()) {
            throw new IllegalStateException("PUBLIC_API_SERVICE_KEY 환경변수가 설정되지 않았습니다.");
        }
        String endpoint = props.getPublicApi().getEndpoints().getAptSilv();
        if (endpoint == null || endpoint.isBlank()) {
            return new SyncResult(0, 0, "분양권전매 엔드포인트 미설정");
        }

        URI uri = UriComponentsBuilder.fromUriString(endpoint)
                .queryParam("serviceKey", serviceKey)
                .queryParam("LAWD_CD", sggCd)
                .queryParam("DEAL_YMD", dealYmd)
                .queryParam("pageNo", 1)
                .queryParam("numOfRows", 1000)
                .build(true)
                .toUri();

        String xml = restClient.get().uri(uri).retrieve().body(String.class);
        if (xml == null || xml.isBlank()) {
            return new SyncResult(0, 0, "응답이 비어 있습니다.");
        }

        int inserted = 0;
        int skipped = 0;
        short currentYear = (short) LocalDate.now().getYear();

        try {
            Document doc = parseXml(xml);
            NodeList items = doc.getElementsByTagName("item");

            for (int i = 0; i < items.getLength(); i++) {
                Element el = (Element) items.item(i);

                String cdealType = text(el, "cdealType");
                boolean isCanceled = !cdealType.isBlank();

                String aptNm = text(el, "aptNm");
                String umdNm = text(el, "umdNm");
                String jibun = text(el, "jibun");
                if (aptNm.isBlank()) {
                    skipped++;
                    continue;
                }

                String finalAptSeq = "SILV-" + sggCd + "-" + umdNm + "-" + aptNm;
                AptComplex complex = complexRepository.findByAptSeq(finalAptSeq)
                        .orElseGet(() -> complexRepository.findFirstBySggCdAndUmdNmAndAptName(sggCd, umdNm, aptNm)
                                .orElseGet(() -> complexRepository.save(AptComplex.builder()
                                        .aptSeq(finalAptSeq)
                                        .aptName(aptNm)
                                        .sggCd(sggCd)
                                        .umdNm(umdNm)
                                        .jibun(jibun)
                                        .buildYear(currentYear)
                                        .build())));

                String dealAmountStr = text(el, "dealAmount").replace(",", "").trim();
                String excluUseArStr = text(el, "excluUseAr").trim();
                String dealYear = text(el, "dealYear").trim();
                String dealMonth = text(el, "dealMonth").trim();
                String dealDay = text(el, "dealDay").trim();
                String floorStr = text(el, "floor").trim();

                if (dealAmountStr.isBlank() || excluUseArStr.isBlank() || dealYear.isBlank()) {
                    skipped++;
                    continue;
                }

                long dealAmount = Long.parseLong(dealAmountStr);
                BigDecimal excluUseAr = new BigDecimal(excluUseArStr);
                short areaType = toAreaBucket(excluUseAr.doubleValue());
                LocalDate dealDate = LocalDate.of(
                        Integer.parseInt(dealYear),
                        Integer.parseInt(dealMonth),
                        Integer.parseInt(dealDay)
                );

                String rawHash = sha256(String.join("|",
                        "SILV", complex.getId().toString(), excluUseArStr, dealAmountStr, dealDate.toString(), floorStr));

                if (tradeRepository.existsByRawHash(rawHash)) {
                    skipped++;
                    continue;
                }

                tradeRepository.save(AptTradeHistory.builder()
                        .complexId(complex.getId())
                        .excluUseAr(excluUseAr)
                        .areaType(areaType)
                        .dealAmount(dealAmount)
                        .dealDate(dealDate)
                        .floor(parseShort(floorStr))
                        .dealingGbn("분양권전매")
                        .isCanceled(isCanceled)
                        .rawHash(rawHash)
                        .build());
                inserted++;
            }
        } catch (Exception e) {
            log.error("Failed to sync silv trades for sggCd={}, dealYmd={}", sggCd, dealYmd, e);
            throw new RuntimeException("분양권전매 실거래가 XML 파싱 실패: " + e.getMessage(), e);
        }

        return new SyncResult(inserted, skipped, "분양권전매 실거래가 적재 완료");
    }

    @Transactional
    public SyncResult syncAptRents(String sggCd, String dealYmd) {
        String serviceKey = props.getPublicApi().getServiceKey();
        if (serviceKey == null || serviceKey.isBlank()) {
            throw new IllegalStateException("PUBLIC_API_SERVICE_KEY 환경변수가 설정되지 않았습니다.");
        }

        URI uri = UriComponentsBuilder.fromUriString(props.getPublicApi().getEndpoints().getAptRent())
                .queryParam("serviceKey", serviceKey)
                .queryParam("LAWD_CD", sggCd)
                .queryParam("DEAL_YMD", dealYmd)
                .queryParam("pageNo", 1)
                .queryParam("numOfRows", 1000)
                .build(true)
                .toUri();

        String xml = restClient.get().uri(uri).retrieve().body(String.class);
        if (xml == null || xml.isBlank()) {
            return new SyncResult(0, 0, "응답이 비어 있습니다.");
        }

        int inserted = 0;
        int skipped = 0;

        try {
            Document doc = parseXml(xml);
            NodeList items = doc.getElementsByTagName("item");

            for (int i = 0; i < items.getLength(); i++) {
                Element el = (Element) items.item(i);
                String aptNm = text(el, "aptNm");
                String umdNm = text(el, "umdNm");

                AptComplex complex = complexRepository
                        .findFirstBySggCdAndUmdNmAndAptName(sggCd, umdNm, aptNm)
                        .orElse(null);
                if (complex == null) {
                    skipped++;
                    continue;
                }

                String depositStr = text(el, "deposit").replace(",", "").trim();
                String monthlyStr = text(el, "monthlyRent").replace(",", "").trim();
                String excluUseArStr = text(el, "excluUseAr").trim();
                String dealYear = text(el, "dealYear").trim();
                String dealMonth = text(el, "dealMonth").trim();
                String dealDay = text(el, "dealDay").trim();
                String floorStr = text(el, "floor").trim();

                if (depositStr.isBlank() || excluUseArStr.isBlank() || dealYear.isBlank()) {
                    skipped++;
                    continue;
                }

                long deposit = Long.parseLong(depositStr);
                int monthlyRent = monthlyStr.isBlank() ? 0 : Integer.parseInt(monthlyStr);
                BigDecimal excluUseAr = new BigDecimal(excluUseArStr);
                short areaType = toAreaBucket(excluUseAr.doubleValue());
                LocalDate dealDate = LocalDate.of(
                        Integer.parseInt(dealYear),
                        Integer.parseInt(dealMonth),
                        Integer.parseInt(dealDay)
                );

                String rawHash = sha256(String.join("|",
                        "RENT", complex.getId().toString(), excluUseArStr, depositStr, String.valueOf(monthlyRent), dealDate.toString(), floorStr));

                if (rentRepository.existsByRawHash(rawHash)) {
                    skipped++;
                    continue;
                }

                rentRepository.save(AptRentHistory.builder()
                        .complexId(complex.getId())
                        .excluUseAr(excluUseAr)
                        .areaType(areaType)
                        .deposit(deposit)
                        .monthlyRent(monthlyRent)
                        .dealDate(dealDate)
                        .floor(parseShort(floorStr))
                        .rawHash(rawHash)
                        .build());
                inserted++;
            }
        } catch (Exception e) {
            log.error("Failed to sync apt rents for sggCd={}, dealYmd={}", sggCd, dealYmd, e);
            throw new RuntimeException("전월세 실거래가 XML 파싱 실패: " + e.getMessage(), e);
        }

        return new SyncResult(inserted, skipped, "전월세 실거래가 적재 완료");
    }

    @Transactional
    @SuppressWarnings("unchecked")
    public SyncResult geocodeMissingComplexes(int limit) {
        String kakaoKey = props.getKakao().getRestApiKey();
        if (kakaoKey == null || kakaoKey.isBlank()) {
            return new SyncResult(0, 0, "KAKAO_REST_API_KEY가 설정되지 않아 좌표 변환을 건너뜁니다.");
        }

        List<Long> ids = complexRepository.findIdsWithoutLocation(limit);
        int updated = 0;
        int skipped = 0;

        for (Long id : ids) {
            AptComplex c = complexRepository.findById(id).orElse(null);
            if (c == null) continue;

            String query = (c.getRoadAddress() != null && !c.getRoadAddress().isBlank())
                    ? c.getRoadAddress()
                    : (c.getUmdNm() + " " + (c.getJibun() != null ? c.getJibun() : c.getAptName()));

            try {
                URI uri = UriComponentsBuilder.fromUriString("https://dapi.kakao.com/v2/local/search/address.json")
                        .queryParam("query", query)
                        .build()
                        .encode()
                        .toUri();

                Map<String, Object> res = restClient.get()
                        .uri(uri)
                        .header(HttpHeaders.AUTHORIZATION, "KakaoAK " + kakaoKey)
                        .retrieve()
                        .body(Map.class);

                List<?> docs = (res != null && res.get("documents") instanceof List<?> d) ? d : List.of();

                // 도로명/지번 주소 검색이 실패하면 "동 + 아파트명" 키워드 검색으로 폴백
                if (docs.isEmpty()) {
                    URI kwUri = UriComponentsBuilder.fromUriString("https://dapi.kakao.com/v2/local/search/keyword.json")
                            .queryParam("query", c.getUmdNm() + " " + c.getAptName())
                            .queryParam("size", 1)
                            .build()
                            .encode()
                            .toUri();
                    Map<String, Object> kwRes = restClient.get()
                            .uri(kwUri)
                            .header(HttpHeaders.AUTHORIZATION, "KakaoAK " + kakaoKey)
                            .retrieve()
                            .body(Map.class);
                    docs = (kwRes != null && kwRes.get("documents") instanceof List<?> d) ? d : List.of();
                }

                if (!docs.isEmpty()) {
                    Map<String, Object> first = (Map<String, Object>) docs.get(0);
                    double lng = Double.parseDouble(String.valueOf(first.get("x")));
                    double lat = Double.parseDouble(String.valueOf(first.get("y")));
                    complexRepository.updateLocation(c.getId(), lng, lat);
                    updated++;
                } else {
                    skipped++;
                }
            } catch (Exception e) {
                log.warn("Geocode failed for complex id={}, query={}: {}", c.getId(), query, e.getMessage());
                skipped++;
            }
        }
        return new SyncResult(updated, skipped, "카카오 좌표 변환 완료");
    }

    @Transactional
    public Map<String, Integer> refreshPoiDistances() {
        int subwayUpdated = complexRepository.updateNearestSubwayForMissing();
        int elemUpdated = complexRepository.updateNearestElemForMissing();
        return Map.of("subwayUpdated", subwayUpdated, "elemUpdated", elemUpdated);
    }

    @Transactional
    public int recalculateScores() {
        scoreRepository.reclassifyTradeAreaTypes();
        scoreRepository.reclassifyRentAreaTypes();
        scoreRepository.deleteStaleAreaScores();
        return scoreRepository.recalculateAllAreaScores();
    }

    /**
     * 국토부 공동주택 단지 목록 + 기본/상세정보 API로 총 세대수·주차대수 보강
     */
    @Transactional
    public SyncResult syncAptMetaBySgg(String sggCd, int maxCount) {
        String serviceKey = props.getPublicApi().getServiceKey();
        if (serviceKey == null || serviceKey.isBlank()) {
            return new SyncResult(0, 0, "PUBLIC_API_SERVICE_KEY 미설정");
        }

        List<AptComplex> targets = complexRepository.findBySggCdAndTotalHouseholdsIsNull(sggCd);
        if (targets.isEmpty()) {
            return new SyncResult(0, 0, "세대수 미입력 단지 없음");
        }

        int updated = 0;
        int skipped = 0;
        try {
            URI listUri = UriComponentsBuilder.fromUriString(props.getPublicApi().getEndpoints().getAptList())
                    .queryParam("serviceKey", serviceKey)
                    .queryParam("sigunguCode", sggCd)
                    .queryParam("pageNo", 1)
                    .queryParam("numOfRows", 500)
                    .build(true)
                    .toUri();

            String listBody = restClient.get().uri(listUri).retrieve().body(String.class);
            if (listBody == null || listBody.isBlank()) {
                return new SyncResult(0, targets.size(), "공동주택 목록 응답 없음");
            }

            java.util.Map<String, String> dongNameToKapt = new java.util.HashMap<>();
            java.util.Map<String, String> nameToKapt = new java.util.HashMap<>();
            if (listBody.trim().startsWith("{")) {
                Map<String, Object> root = objectMapper.readValue(listBody, new TypeReference<>() {});
                Object itemsObj = extractNested(root, "response", "body", "items");
                if (itemsObj instanceof List<?> list) {
                    for (Object obj : list) {
                        if (!(obj instanceof Map<?, ?> m)) continue;
                        String code = m.get("kaptCode") != null ? String.valueOf(m.get("kaptCode")).trim() : "";
                        String name = normalizeAptName(m.get("kaptName") != null ? String.valueOf(m.get("kaptName")) : "");
                        String dong = m.get("as3") != null ? String.valueOf(m.get("as3")).trim() : "";
                        if (!code.isBlank() && !name.isBlank()) {
                            if (!dong.isBlank()) dongNameToKapt.putIfAbsent(dong + "|" + name, code);
                            nameToKapt.putIfAbsent(name, code);
                        }
                    }
                }
            } else {
                Document doc = parseXml(listBody);
                NodeList items = doc.getElementsByTagName("item");
                for (int i = 0; i < items.getLength(); i++) {
                    Element el = (Element) items.item(i);
                    String code = text(el, "kaptCode");
                    String name = normalizeAptName(text(el, "kaptName"));
                    String dong = text(el, "as3");
                    if (!code.isBlank() && !name.isBlank()) {
                        if (!dong.isBlank()) dongNameToKapt.putIfAbsent(dong + "|" + name, code);
                        nameToKapt.putIfAbsent(name, code);
                    }
                }
            }

            java.util.Set<String> assignedKaptInBatch = new java.util.HashSet<>();
            int processed = 0;
            for (AptComplex c : targets) {
                if (processed >= maxCount) break;
                String norm = normalizeAptName(c.getAptName());
                String dong = c.getUmdNm() != null ? c.getUmdNm().trim() : "";
                String kaptCode = dongNameToKapt.get(dong + "|" + norm);
                if (kaptCode == null) {
                    kaptCode = nameToKapt.get(norm);
                }
                if (kaptCode == null && !dong.isBlank()) {
                    String dongStem = dong.replaceAll("(동|가|로)$", "");
                    String strippedNorm = dongStem.length() >= 2 ? norm.replace(dongStem, "") : norm;
                    for (var entry : dongNameToKapt.entrySet()) {
                        if (entry.getKey().startsWith(dong + "|")) {
                            String candidateName = entry.getKey().substring(dong.length() + 1);
                            String strippedCand = dongStem.length() >= 2 ? candidateName.replace(dongStem, "") : candidateName;
                            if (candidateName.contains(norm) || norm.contains(candidateName)
                                    || (!strippedNorm.isBlank() && !strippedCand.isBlank()
                                    && (strippedCand.equals(strippedNorm)
                                        || (strippedNorm.length() >= 2 && strippedCand.contains(strippedNorm))
                                        || (strippedCand.length() >= 2 && strippedNorm.contains(strippedCand))))) {
                                kaptCode = entry.getValue();
                                break;
                            }
                        }
                    }
                }
                if (kaptCode == null && norm.length() >= 3) {
                    // 어순 바뀜 매칭 (예: 포레나노원 <-> 노원포레나)
                    for (var entry : nameToKapt.entrySet()) {
                        String cand = entry.getKey();
                        if (cand.length() == norm.length() && sameKoreanChars(norm, cand)) {
                            kaptCode = entry.getValue();
                            break;
                        }
                    }
                }
                if (kaptCode == null) {
                    skipped++;
                    continue;
                }
                processed++;

                try {
                    Thread.sleep(180);
                    URI basisUri = UriComponentsBuilder.fromUriString(props.getPublicApi().getEndpoints().getAptBasis())
                            .queryParam("serviceKey", serviceKey)
                            .queryParam("kaptCode", kaptCode)
                            .build(true)
                            .toUri();
                    String basisBody = restClient.get().uri(basisUri).retrieve().body(String.class);
                    Integer hh = extractFieldInt(basisBody, "kaptdaCnt");
                    if (hh == null || hh <= 0) {
                        hh = extractFieldInt(basisBody, "hoCnt");
                    }
                    String hallType = extractFieldStr(basisBody, "codeHallNm");

                    URI dtlUri = UriComponentsBuilder.fromUriString(props.getPublicApi().getEndpoints().getAptDetail())
                            .queryParam("serviceKey", serviceKey)
                            .queryParam("kaptCode", kaptCode)
                            .build(true)
                            .toUri();
                    String dtlBody = restClient.get().uri(dtlUri).retrieve().body(String.class);
                    int ground = safeZero(extractFieldInt(dtlBody, "kaptdPcnt"));
                    int under = safeZero(extractFieldInt(dtlBody, "kaptdPcntu"));
                    Integer totalParking = (ground + under > 0) ? (ground + under) : null;
                    int evGround = safeZero(extractFieldInt(dtlBody, "groundElChargerCnt"));
                    int evUnder = safeZero(extractFieldInt(dtlBody, "undergroundElChargerCnt"));
                    Integer evChargers = (evGround + evUnder > 0) ? (evGround + evUnder) : null;

                    if (hh != null && hh > 0) {
                        if (!assignedKaptInBatch.contains(kaptCode) && !complexRepository.existsByKaptCode(kaptCode)) {
                            c.setKaptCode(kaptCode);
                            assignedKaptInBatch.add(kaptCode);
                        }
                        c.setTotalHouseholds(hh);
                        if (hallType != null && !hallType.isBlank()) {
                            c.setHallType(hallType.trim());
                        }
                        if (totalParking != null && totalParking > 0) {
                            c.setTotalParking(totalParking);
                            c.setParkingPerHousehold(BigDecimal.valueOf((double) totalParking / hh)
                                    .setScale(2, java.math.RoundingMode.HALF_UP));
                            c.setUndergroundParkingRatio(BigDecimal.valueOf((under * 100.0) / totalParking)
                                    .setScale(1, java.math.RoundingMode.HALF_UP));
                        }
                        if (evChargers != null) {
                            c.setEvChargerCount(evChargers);
                        }
                        complexRepository.save(c);
                        updated++;
                    } else {
                        skipped++;
                    }
                } catch (Exception e) {
                    log.warn("Apt meta sync failed for {} ({}): {}", c.getAptName(), kaptCode, e.getMessage());
                    skipped++;
                }
            }
        } catch (Exception e) {
            log.warn("Apt list lookup failed for sggCd={}: {}", sggCd, e.getMessage());
            return new SyncResult(updated, skipped, "공동주택 메타 조회 오류: " + e.getMessage());
        }

        return new SyncResult(updated, skipped, "공동주택 세대수·주차대수 동기화 완료");
    }

    private String normalizeAptName(String name) {
        if (name == null) return "";
        return name.replaceAll("\\s+", "")
                .replaceAll("\\(.*?\\)", "")
                .replace("아파트", "")
                .replace("단지", "")
                .replace("고층", "")
                .replace("저층", "")
                .replace("타운", "")
                .replace("마을", "")
                .replaceAll("(\\d+)차$", "$1")
                .trim();
    }

    private boolean sameKoreanChars(String a, String b) {
        char[] ca = a.toCharArray();
        char[] cb = b.toCharArray();
        java.util.Arrays.sort(ca);
        java.util.Arrays.sort(cb);
        return java.util.Arrays.equals(ca, cb);
    }

    private int parseIntSafe(String s) {
        if (s == null || s.isBlank()) return 0;
        try {
            return (int) Math.round(Double.parseDouble(s.replace(",", "").trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private int safeZero(Integer v) {
        return v == null ? 0 : v;
    }

    private Object extractNested(Map<String, Object> root, String... keys) {
        Object cur = root;
        for (String k : keys) {
            if (cur instanceof Map<?, ?> m) cur = m.get(k);
            else return null;
        }
        return cur;
    }

    private Integer extractFieldInt(String body, String fieldName) {
        String s = extractFieldStr(body, fieldName);
        if (s == null || s.isBlank()) return null;
        int v = parseIntSafe(s);
        return v > 0 ? v : null;
    }

    @SuppressWarnings("unchecked")
    private String extractFieldStr(String body, String fieldName) {
        if (body == null || body.isBlank()) return null;
        try {
            if (body.trim().startsWith("{")) {
                Map<String, Object> root = objectMapper.readValue(body, new TypeReference<>() {});
                Object item = extractNested(root, "response", "body", "item");
                if (item instanceof Map<?, ?> m && m.get(fieldName) != null) {
                    String val = String.valueOf(m.get(fieldName)).trim();
                    return "null".equalsIgnoreCase(val) ? null : val;
                }
            } else {
                Document doc = parseXml(body);
                NodeList nl = doc.getElementsByTagName(fieldName);
                if (nl.getLength() > 0 && nl.item(0) != null) {
                    String val = nl.item(0).getTextContent();
                    return val != null ? val.trim() : null;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /**
     * 국토부 건축물대장 총괄표제부 API로 실제 용적률(far)·건폐율(bcr) 보강
     */
    @Transactional
    public SyncResult syncBuildingFarBySgg(String sggCd, int maxCount) {
        String serviceKey = props.getPublicApi().getServiceKey();
        String endpoint = props.getPublicApi().getEndpoints().getBuildingRecap();
        if (serviceKey == null || serviceKey.isBlank() || endpoint == null || endpoint.isBlank()) {
            return new SyncResult(0, 0, "건축물대장 API 미설정");
        }

        List<AptComplex> targets = new java.util.ArrayList<>(complexRepository.findBySggCdAndFarIsNull(sggCd));
        // 세대수(total_households)가 비어있는 단지부터 최우선으로 보강
        targets.sort(java.util.Comparator.comparingInt(c -> c.getTotalHouseholds() == null ? 0 : 1));
        int updated = 0;
        int skipped = 0;
        int processed = 0;

        for (AptComplex c : targets) {
            if (processed >= maxCount) break;
            if (c.getJibun() == null || c.getJibun().isBlank()) {
                skipped++;
                continue;
            }
            processed++;

            String[] jb = c.getJibun().replaceAll("[^0-9-]", "").split("-");
            String bun = jb.length > 0 && !jb[0].isBlank() ? String.format("%04d", parseIntSafe(jb[0])) : "0000";
            String ji = jb.length > 1 && !jb[1].isBlank() ? String.format("%04d", parseIntSafe(jb[1])) : "0000";

            try {
                String bjdongCd = resolveBjdongCdViaKakao(c.getUmdNm() + " " + c.getJibun());
                if (bjdongCd == null || bjdongCd.length() != 5) {
                    skipped++;
                    continue;
                }
                URI uri = UriComponentsBuilder.fromUriString(endpoint)
                        .queryParam("serviceKey", serviceKey)
                        .queryParam("sigunguCd", sggCd)
                        .queryParam("bjdongCd", bjdongCd)
                        .queryParam("bun", bun)
                        .queryParam("ji", ji)
                        .queryParam("numOfRows", 5)
                        .queryParam("pageNo", 1)
                        .build(true)
                        .toUri();

                String xml = restClient.get().uri(uri).retrieve().body(String.class);
                if (xml == null || xml.isBlank()) {
                    skipped++;
                    continue;
                }

                Document doc = parseXml(xml);
                NodeList items = doc.getElementsByTagName("item");
                boolean found = false;
                for (int i = 0; i < items.getLength(); i++) {
                    Element el = (Element) items.item(i);
                    String vlRatStr = text(el, "vlRat").trim(); // 용적률(%)
                    String bcRatStr = text(el, "bcRat").trim(); // 건폐율(%)
                    int hhldCnt = parseIntSafe(text(el, "hhldCnt")); // 총 세대수
                    int totPkngCnt = parseIntSafe(text(el, "totPkngCnt")); // 총 주차대수
                    boolean changed = false;

                    if (!vlRatStr.isBlank()) {
                        BigDecimal far = new BigDecimal(vlRatStr);
                        if (far.compareTo(BigDecimal.ZERO) > 0 && far.compareTo(new BigDecimal("1500")) < 0) {
                            c.setFar(far.setScale(2, java.math.RoundingMode.HALF_UP));
                            changed = true;
                        }
                    }
                    if (!bcRatStr.isBlank()) {
                        BigDecimal bcr = new BigDecimal(bcRatStr);
                        if (bcr.compareTo(BigDecimal.ZERO) > 0 && bcr.compareTo(new BigDecimal("100")) <= 0) {
                            c.setBcr(bcr.setScale(2, java.math.RoundingMode.HALF_UP));
                            changed = true;
                        }
                    }
                    if (c.getTotalHouseholds() == null && hhldCnt > 0) {
                        c.setTotalHouseholds(hhldCnt);
                        changed = true;
                    }
                    if (c.getParkingPerHousehold() == null && totPkngCnt > 0 && c.getTotalHouseholds() != null && c.getTotalHouseholds() > 0) {
                        c.setParkingPerHousehold(BigDecimal.valueOf((double) totPkngCnt / c.getTotalHouseholds())
                                .setScale(2, java.math.RoundingMode.HALF_UP));
                        changed = true;
                    }
                    if (changed) {
                        complexRepository.save(c);
                        updated++;
                        found = true;
                        break;
                    }
                }
                Thread.sleep(120);
                if (!found) skipped++;
            } catch (Exception e) {
                log.warn("Building recap FAR sync failed for {}: {}", c.getAptName(), e.getMessage());
                skipped++;
            }
        }
        return new SyncResult(updated, skipped, "건축물대장 용적률·건폐율 동기화 완료");
    }

    @SuppressWarnings("unchecked")
    private String resolveBjdongCdViaKakao(String query) {
        String kakaoKey = props.getKakao().getRestApiKey();
        if (kakaoKey == null || kakaoKey.isBlank() || query == null || query.isBlank()) return null;
        try {
            URI uri = UriComponentsBuilder.fromUriString("https://dapi.kakao.com/v2/local/search/address.json")
                    .queryParam("query", query.trim())
                    .queryParam("size", 1)
                    .build()
                    .encode()
                    .toUri();
            Map<String, Object> res = restClient.get()
                    .uri(uri)
                    .header(HttpHeaders.AUTHORIZATION, "KakaoAK " + kakaoKey.trim())
                    .retrieve()
                    .body(Map.class);
            if (res != null && res.get("documents") instanceof List<?> docs && !docs.isEmpty()) {
                Map<String, Object> first = (Map<String, Object>) docs.get(0);
                if (first.get("address") instanceof Map<?, ?> addr && addr.get("b_code") != null) {
                    String bCode = String.valueOf(addr.get("b_code")).trim();
                    if (bCode.length() >= 10) return bCode.substring(5, 10);
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private Document parseXml(String xml) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        return factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
    }

    private String text(Element parent, String tag) {
        NodeList nl = parent.getElementsByTagName(tag);
        if (nl.getLength() == 0 || nl.item(0) == null) return "";
        String val = nl.item(0).getTextContent();
        return val == null ? "" : val.trim();
    }

    private Short parseShort(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return Short.parseShort(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private short toAreaBucket(double excluUseAr) {
        // 실제 전용면적 정수(㎡) 기준으로 평형 세분화 (예: 41㎡=17평, 44㎡=18평, 49㎡=20평, 59㎡=24평, 84㎡=34평)
        return (short) Math.max(10, Math.floor(excluUseAr));
    }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public record SyncResult(int inserted, int skipped, String message) {}
}
