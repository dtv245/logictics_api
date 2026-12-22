package com.company.logicstic.dto.load;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** The complete list of cargo lines; an empty list removes them all. Line numbers follow list order. */
public record ReplaceLoadItemsRequest(
        @NotNull @Size(max = 200) List<@Valid @NotNull LoadItemRequest> items) {}
