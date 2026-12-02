package kr.chapchap.consumption.application.service;

import kr.chapchap.consumption.application.command.ConsumptionSearchCommand;
import kr.chapchap.consumption.application.info.AcquiredStickerInfo;
import kr.chapchap.consumption.application.info.ConsumptionActivityInfo;
import kr.chapchap.consumption.application.info.ConsumptionCalendarRecordInfo;
import kr.chapchap.consumption.application.info.ConsumptionDetailInfo;
import kr.chapchap.consumption.application.info.ConsumptionVisualInfo;
import kr.chapchap.consumption.application.info.ConsumptionInfo;
import kr.chapchap.consumption.application.info.ConsumptionScrollInfo;
import kr.chapchap.consumption.application.info.PlaceSummaryInfo;
import kr.chapchap.consumption.application.port.ConsumptionImageStorage;
import kr.chapchap.consumption.application.port.PlaceSummaryLookupPort;
import kr.chapchap.consumption.domain.entity.Consumption;
import kr.chapchap.consumption.domain.entity.ConsumptionImage;
import kr.chapchap.consumption.domain.entity.PlaceStickerRow;
import kr.chapchap.consumption.domain.entity.PlaceVisitOrderRow;
import kr.chapchap.consumption.domain.entity.StickerItem;
import kr.chapchap.consumption.domain.repository.ConsumptionImageRepository;
import kr.chapchap.consumption.domain.repository.ConsumptionQueryRepository;
import kr.chapchap.consumption.domain.repository.ConsumptionRepository;
import kr.chapchap.consumption.exception.ConsumptionErrorCode;
import kr.chapchap.core.exception.BusinessException;
import kr.chapchap.place.application.info.PlacePhotoInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Transactional(readOnly = true)
@Service
public class ConsumptionQueryService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final String UNKNOWN_PLACE_NAME = "알 수 없는 가게";
    private static final PlaceSummaryInfo UNKNOWN_PLACE_SUMMARY =
            new PlaceSummaryInfo(UNKNOWN_PLACE_NAME, null, null, null, null);

    private final ConsumptionQueryRepository consumptionQueryRepository;
    private final ConsumptionRepository consumptionRepository;
    private final ConsumptionImageRepository consumptionImageRepository;
    private final ConsumptionImageStorage consumptionImageStorage;
    private final PlaceSummaryLookupPort placeSummaryLookupPort;
    private final PlaceThumbnailBatchLookup placeThumbnailBatchLookup;
    private final StickerQueryService stickerQueryService;
    private final ConsumptionVisualBatchResolver consumptionVisualBatchResolver;

    public boolean hasPastRecords(Long userId) {
        return consumptionRepository.existsByUserIdAndPurchaseDateBefore(userId, LocalDate.now(SEOUL));
    }

    public ConsumptionDetailInfo getDetail(Long userId, Long consumptionId) {
        Consumption consumption = consumptionRepository.findByIdAndUserId(consumptionId, userId)
                .orElseThrow(() -> new BusinessException(ConsumptionErrorCode.CONSUMPTION_NOT_FOUND));
        Map<Long, PlaceSummaryInfo> summaries = placeSummaryLookupPort.findSummaries(List.of(consumption.getPlaceId()));
        PlaceSummaryInfo place = summaries.get(consumption.getPlaceId());
        if (place == null) {
            throw new BusinessException(ConsumptionErrorCode.PLACE_LOCATION_NOT_FOUND);
        }
        String imageUrl = null;
        StickerItem sticker = null;
        if (consumption.getImageId() != null) {
            ConsumptionImage image = consumptionImageRepository.findByIdAndUserId(consumption.getImageId(), userId)
                    .filter(ConsumptionImage::isAttached)
                    .orElseThrow(() -> new BusinessException(ConsumptionErrorCode.IMAGE_NOT_FOUND));
            imageUrl = consumptionImageStorage.createReadUrl(image.getObjectKey());
        } else {
            sticker = stickerQueryService.findItems(List.of(consumption.getStickerItemId()))
                    .get(consumption.getStickerItemId());
        }
        PlacePhotoInfo thumbnail = findThumbnails(List.of(consumption), summaries).get(consumption.getPlaceId());
        return new ConsumptionDetailInfo(
                consumption.getId(),
                consumption.getPlaceId(),
                place.googlePlaceId(),
                place.name(),
                place.address(),
                place.latitude(),
                place.longitude(),
                thumbnail != null ? thumbnail.thumbnailUrl() : null,
                consumption.getPurchaseDate(),
                consumption.getPurchaseTime(),
                consumption.getAmount(),
                consumption.getCategory(),
                consumption.getStickerItemId(),
                sticker != null ? sticker.getCategory() : null,
                sticker != null ? sticker.getName() : null,
                consumption.getImageId(),
                imageUrl,
                consumption.getMemo()
        );
    }

    public ConsumptionScrollInfo search(ConsumptionSearchCommand command) {
        YearMonth yearMonth = command.yearMonth();
        LocalDate monthStart = yearMonth.atDay(1);
        LocalDate monthEndExclusive = yearMonth.plusMonths(1).atDay(1);

        int fetchSize = command.size() + 1;
        List<Consumption> fetched = consumptionQueryRepository.searchByCursor(
                command.userId(),
                monthStart,
                monthEndExclusive,
                command.cursorPurchaseDate(),
                command.cursorPurchaseTime(),
                command.cursorId(),
                fetchSize
        );

        boolean hasNext = fetched.size() > command.size();
        List<Consumption> content = hasNext ? fetched.subList(0, command.size()) : fetched;

        List<Long> placeIds = content.stream().map(Consumption::getPlaceId).distinct().toList();
        Map<Long, PlaceSummaryInfo> summaries = placeSummaryLookupPort.findSummaries(placeIds);
        Map<Long, PlacePhotoInfo> thumbnails = findThumbnails(content, summaries);

        List<ConsumptionInfo> consumptions = content.stream()
                .map(consumption -> {
                    PlaceSummaryInfo summary = summaries.getOrDefault(consumption.getPlaceId(), UNKNOWN_PLACE_SUMMARY);
                    PlacePhotoInfo photo = thumbnails.get(consumption.getPlaceId());
                    return ConsumptionInfo.of(
                            consumption,
                            summary.name(),
                            photo != null ? photo.thumbnailUrl() : null
                    );
                })
                .toList();

        Consumption last = content.isEmpty() ? null : content.get(content.size() - 1);

        return new ConsumptionScrollInfo(
                consumptions,
                hasNext,
                last != null ? last.getPurchaseDate() : null,
                last != null ? last.getPurchaseTime() : null,
                last != null ? last.getId() : null
        );
    }

    private Map<Long, PlacePhotoInfo> findThumbnails(List<Consumption> content, Map<Long, PlaceSummaryInfo> summaries) {
        Map<Long, String> googlePlaceIdsByPlaceId = new LinkedHashMap<>();
        for (Consumption consumption : content) {
            PlaceSummaryInfo summary = summaries.get(consumption.getPlaceId());
            String googlePlaceId = summary != null ? summary.googlePlaceId() : null;
            if (googlePlaceId != null && !googlePlaceId.isBlank()) {
                googlePlaceIdsByPlaceId.putIfAbsent(consumption.getPlaceId(), googlePlaceId);
            }
        }
        return placeThumbnailBatchLookup.findThumbnails(googlePlaceIdsByPlaceId);
    }

    public List<ConsumptionActivityInfo> getActivities(Long userId, LocalDate from, LocalDate toExclusive) {
        return consumptionQueryRepository.findAllByUserAndDateRange(userId, from, toExclusive).stream()
                .map(ConsumptionActivityInfo::from)
                .toList();
    }

    // 리포트 캘린더용 - 기간 내 전체 소비기록
    public List<ConsumptionCalendarRecordInfo> getActivitiesForCalendar(Long userId, LocalDate from, LocalDate toExclusive) {
        return consumptionQueryRepository.findAllByUserAndDateRange(userId, from, toExclusive).stream()
                .map(ConsumptionCalendarRecordInfo::from)
                .toList();
    }

    //  이전 전체 방문을 날짜순으로 정렬
    public Map<Long, Integer> getVisitOrdinals(Long userId, List<Long> placeIds, LocalDate toExclusive) {
        List<PlaceVisitOrderRow> rows = consumptionQueryRepository.findVisitOrderRowsByPlaces(userId, placeIds, toExclusive);

        Map<Long, List<PlaceVisitOrderRow>> rowsByPlace = rows.stream()
                .collect(Collectors.groupingBy(PlaceVisitOrderRow::placeId, LinkedHashMap::new, Collectors.toList()));

        Map<Long, Integer> ordinalsByConsumptionId = new HashMap<>();
        rowsByPlace.values().forEach(placeRows -> {
            List<PlaceVisitOrderRow> sorted = placeRows.stream()
                    .sorted(Comparator.comparing(PlaceVisitOrderRow::purchaseDate)
                            .thenComparing(PlaceVisitOrderRow::purchaseTime, Comparator.nullsFirst(Comparator.naturalOrder()))
                            .thenComparing(PlaceVisitOrderRow::consumptionId))
                    .toList();
            for (int i = 0; i < sorted.size(); i++) {
                ordinalsByConsumptionId.put(sorted.get(i).consumptionId(), i + 1);
            }
        });
        return ordinalsByConsumptionId;
    }

    public List<Long> getActiveUserIds(LocalDate from, LocalDate toExclusive) {
        return consumptionQueryRepository.findDistinctUserIdsByDateRange(from, toExclusive);
    }

    public Optional<YearMonth> getFirstAvailableYearMonth(Long userId) {
        return consumptionQueryRepository.findEarliestPurchaseDate(userId)
                .map(YearMonth::from);
    }


    public List<AcquiredStickerInfo> findRecentAcquiredStickers(Long userId, LocalDate from, LocalDate toExclusive) {
        List<PlaceStickerRow> rows = consumptionQueryRepository.findRecentStickerRowsByUser(userId, from, toExclusive);
        Map<Long, String> namesById = stickerQueryService.findNames(
                rows.stream().map(PlaceStickerRow::stickerItemId).toList());

        return rows.stream()
                .filter(row -> namesById.get(row.stickerItemId()) != null)
                .map(row -> new AcquiredStickerInfo(namesById.get(row.stickerItemId()), row.receivedAt()))
                .toList();
    }

    // 월간 리포트 1위 장소용 - 특정 장소+기간으로 좁힌 최근 방문 비주얼(스티커 또는 사진, 최신순)
    public List<ConsumptionVisualInfo> findRecentVisualsByPlace(Long userId, Long placeId, LocalDate from, LocalDate toExclusive, Integer limit) {
        List<PlaceStickerRow> rows = consumptionQueryRepository.findRecentStickersByPlace(userId, placeId, from, toExclusive, limit);
        List<Long> consumptionIds = rows.stream().map(PlaceStickerRow::consumptionId).toList();
        Map<Long, ConsumptionVisualInfo> visualsByConsumptionId =
                consumptionVisualBatchResolver.resolveByConsumptionIds(userId, consumptionIds);

        return consumptionIds.stream()
                .map(visualsByConsumptionId::get)
                .filter(visual -> visual != null)
                .toList();
    }
}
