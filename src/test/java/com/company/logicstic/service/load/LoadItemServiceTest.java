package com.company.logicstic.service.load;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.dto.load.LoadItemRequest;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.LoadItem;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.repository.LoadItemRepository;
import com.company.logicstic.repository.LoadRepository;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoadItemServiceTest {

    @Mock
    LoadRepository loads;

    @Mock
    LoadItemRepository items;

    LoadItemService service;
    final UUID loadId = UUID.randomUUID();
    Load load;

    @BeforeEach
    void setUp() {
        service = new LoadItemService(loads, items);
        load = new Load();
        load.setId(loadId);
        load.setStatus("OPEN");
        load.setWeightLbs(1000.0);
        load.setVolumeCuft(100.0);
    }

    private static LoadItemRequest line(String unit, Double lbs, Double cuft) {
        return new LoadItemRequest("  Thùng nước giải khát ", " SKU-1 ", 10, unit, lbs, cuft);
    }

    @Test
    void replaceNumbersLinesInOrderAndNormalisesText() {
        when(loads.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));
        when(items.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        var view = service.replace(loadId, List.of(line("pallet", 600.0, 60.0), line("CARTON", 400.0, 40.0)));

        verify(items).deleteByLoadId(loadId);
        assertEquals(List.of(1, 2), view.items().stream().map(i -> i.lineNo()).toList());
        assertEquals("Thùng nước giải khát", view.items().get(0).description());
        assertEquals("SKU-1", view.items().get(0).sku());
        assertEquals("PALLET", view.items().get(0).unit());
        assertEquals(1000.0, view.totalWeightLbs());
        assertEquals(100.0, view.totalVolumeCuft());
    }

    @Test
    void emptyListRemovesAllLines() {
        when(loads.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));
        when(items.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        var view = service.replace(loadId, List.of());

        verify(items).deleteByLoadId(loadId);
        assertEquals(0, view.items().size());
        assertNull(view.totalWeightLbs());
    }

    @Test
    void finalLoadIsImmutable() {
        load.setStatus("delivered");
        when(loads.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));

        var error = assertThrows(ApiException.class, () -> service.replace(loadId, List.of(line("PIECE", null, null))));

        assertEquals("LOAD_IMMUTABLE_STATUS", error.getCode());
        verify(items, never()).deleteByLoadId(loadId);
    }

    @Test
    void unknownUnitIsRejectedBeforeAnyWrite() {
        when(loads.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));

        var error = assertThrows(ApiException.class, () -> service.replace(loadId, List.of(line("TON", null, null))));

        assertEquals("LOAD_ITEM_UNIT_INVALID", error.getCode());
        verify(items, never()).deleteByLoadId(loadId);
    }

    @Test
    void fullyWeighedLinesMustMatchTheLoadWeight() {
        when(loads.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));

        var error = assertThrows(
                ApiException.class,
                () -> service.replace(loadId, List.of(line("PALLET", 600.0, null), line("PALLET", 300.0, null))));

        assertEquals("LOAD_ITEMS_WEIGHT_MISMATCH", error.getCode());
        verify(items, never()).deleteByLoadId(loadId);
    }

    @Test
    void weightRulesAllowRoundingPartialLinesAndLoadsWithoutWeight() {
        // kg→lbs rounding per line stays within the tolerance
        assertDoesNotThrow(() -> LoadItemService.checkAgainstLoad(List.of(500.4, 500.4), 1000.0, 1.0, "C", "weight"));
        // only some lines weighed: their sum may be below the load weight but not above it
        assertDoesNotThrow(
                () -> LoadItemService.checkAgainstLoad(Arrays.asList(400.0, null), 1000.0, 1.0, "C", "weight"));
        assertThrows(
                ApiException.class,
                () -> LoadItemService.checkAgainstLoad(Arrays.asList(1200.0, null), 1000.0, 1.0, "C", "weight"));
        // a load without its own weight accepts any lines
        assertDoesNotThrow(() -> LoadItemService.checkAgainstLoad(List.of(5.0), null, 1.0, "C", "weight"));
    }

    @Test
    void volumeMismatchHasItsOwnCode() {
        when(loads.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));

        var error =
                assertThrows(ApiException.class, () -> service.replace(loadId, List.of(line("PALLET", 1000.0, 50.0))));

        assertEquals("LOAD_ITEMS_VOLUME_MISMATCH", error.getCode());
    }

    @Test
    void readReturnsLinesSortedWithTotals() {
        LoadItem second = new LoadItem();
        second.setLineNo(2);
        second.setDescription("B");
        second.setQuantity(1);
        second.setUnit("BAG");
        second.setWeightLbs(5.0);
        LoadItem first = new LoadItem();
        first.setLineNo(1);
        first.setDescription("A");
        first.setQuantity(2);
        first.setUnit("BAG");
        when(loads.findById(loadId)).thenReturn(Optional.of(load));
        when(items.findByLoadIdOrderByLineNoAsc(loadId)).thenReturn(List.of(second, first));

        var view = service.get(loadId);

        assertEquals(
                List.of("A", "B"),
                view.items().stream().map(i -> i.description()).toList());
        assertEquals(5.0, view.totalWeightLbs());
        assertEquals(1000.0, view.loadWeightLbs());
    }
}
