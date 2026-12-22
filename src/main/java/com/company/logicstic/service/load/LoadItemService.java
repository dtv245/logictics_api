package com.company.logicstic.service.load;

import com.company.logicstic.dto.load.LoadItemRequest;
import com.company.logicstic.dto.load.LoadItemView;
import com.company.logicstic.dto.load.LoadItemsView;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.LoadItem;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.ErrorCode;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.LoadItemRepository;
import com.company.logicstic.repository.LoadRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cargo lines of a load. The load's own weight/volume stay the pricing basis; when lines are
 * weighed (or measured) they must agree with it, so the lines never contradict what was priced.
 */
@Service
@RequiredArgsConstructor
public class LoadItemService {

    public static final Set<String> UNITS =
            Set.of("PALLET", "CARTON", "PIECE", "BAG", "DRUM", "CRATE", "ROLL", "OTHER");
    /** Rounding slack for kg→lbs conversions done per line on the client. */
    static final double WEIGHT_TOLERANCE_LBS = 1.0;

    static final double VOLUME_TOLERANCE_CUFT = 0.1;
    private static final Set<String> FINAL_STATUSES = Set.of("DELIVERED", "COMPLETED", "CANCELLED");

    private final LoadRepository loads;
    private final LoadItemRepository items;

    @Transactional(readOnly = true)
    public LoadItemsView get(UUID loadId) {
        Load load =
                loads.findById(loadId).orElseThrow(() -> new ResourceNotFoundException("Load not found: " + loadId));
        return view(load, items.findByLoadIdOrderByLineNoAsc(loadId));
    }

    @Transactional
    public LoadItemsView replace(UUID loadId, List<LoadItemRequest> requested) {
        Load load = loads.findByIdForUpdate(loadId)
                .orElseThrow(() -> new ResourceNotFoundException("Load not found: " + loadId));
        String status = load.getStatus() == null ? null : load.getStatus().toUpperCase(Locale.ROOT);
        if (status != null && FINAL_STATUSES.contains(status)) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    ErrorCode.LOAD_IMMUTABLE_STATUS.code(),
                    "Cargo lines of a delivered, completed or cancelled load cannot change",
                    Map.of("status", load.getStatus()));
        }
        List<LoadItemRequest> lines = requested == null ? List.of() : requested;
        List<String> units = new ArrayList<>();
        for (LoadItemRequest line : lines) {
            String unit = line.unit() == null ? "" : line.unit().trim().toUpperCase(Locale.ROOT);
            if (!UNITS.contains(unit)) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "LOAD_ITEM_UNIT_INVALID",
                        "Unsupported cargo unit: " + line.unit(),
                        Map.of(
                                "unit",
                                String.valueOf(line.unit()),
                                "allowed",
                                UNITS.stream().sorted().toList()));
            }
            units.add(unit);
        }
        checkAgainstLoad(
                lines.stream().map(LoadItemRequest::weightLbs).toList(),
                load.getWeightLbs(),
                WEIGHT_TOLERANCE_LBS,
                "LOAD_ITEMS_WEIGHT_MISMATCH",
                "weight");
        checkAgainstLoad(
                lines.stream().map(LoadItemRequest::volumeCuft).toList(),
                load.getVolumeCuft(),
                VOLUME_TOLERANCE_CUFT,
                "LOAD_ITEMS_VOLUME_MISMATCH",
                "volume");

        items.deleteByLoadId(loadId);
        List<LoadItem> saved = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            LoadItemRequest line = lines.get(i);
            LoadItem item = new LoadItem();
            item.setLoad(load);
            item.setLineNo(i + 1);
            item.setDescription(line.description().trim());
            item.setSku(
                    line.sku() == null || line.sku().isBlank()
                            ? null
                            : line.sku().trim());
            item.setQuantity(line.quantity());
            item.setUnit(units.get(i));
            item.setWeightLbs(line.weightLbs());
            item.setVolumeCuft(line.volumeCuft());
            saved.add(item);
        }
        return view(load, items.saveAll(saved));
    }

    /**
     * When every line carries the measure its sum must equal the load's figure; when only some do,
     * their sum must not exceed it. A load without the figure accepts any lines.
     */
    static void checkAgainstLoad(
            List<Double> lineValues, Double loadValue, double tolerance, String code, String measure) {
        if (loadValue == null) {
            return;
        }
        List<Double> known = lineValues.stream().filter(Objects::nonNull).toList();
        if (known.isEmpty()) {
            return;
        }
        double sum = known.stream().mapToDouble(Double::doubleValue).sum();
        boolean complete = known.size() == lineValues.size();
        boolean mismatch = complete ? Math.abs(sum - loadValue) > tolerance : sum > loadValue + tolerance;
        if (mismatch) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    code,
                    "Cargo lines " + measure + " (" + round(sum) + ") does not match the load " + measure + " ("
                            + round(loadValue) + ")",
                    Map.of("linesTotal", round(sum), "loadTotal", round(loadValue), "allLinesMeasured", complete));
        }
    }

    private static LoadItemsView view(Load load, List<LoadItem> rows) {
        List<LoadItem> sorted =
                rows.stream().sorted(Comparator.comparing(LoadItem::getLineNo)).toList();
        return new LoadItemsView(
                load.getId(),
                sorted.stream().map(LoadItemView::of).toList(),
                total(sorted.stream().map(LoadItem::getWeightLbs).toList()),
                total(sorted.stream().map(LoadItem::getVolumeCuft).toList()),
                load.getWeightLbs(),
                load.getVolumeCuft());
    }

    private static Double total(List<Double> values) {
        List<Double> known = values.stream().filter(Objects::nonNull).toList();
        return known.isEmpty()
                ? null
                : known.stream().mapToDouble(Double::doubleValue).sum();
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
