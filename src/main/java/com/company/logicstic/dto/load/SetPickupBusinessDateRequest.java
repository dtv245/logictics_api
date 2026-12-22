package com.company.logicstic.dto.load;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;

public record SetPickupBusinessDateRequest(
        @NotNull LocalDate requestedPickupBusinessDate,
        @NotNull @Valid PickupBusinessDateProvenance provenance,
        UUID expectedChangeId) {}
