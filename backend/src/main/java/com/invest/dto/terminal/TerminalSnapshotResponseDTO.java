package com.invest.dto.terminal;

import java.time.Instant;
import java.util.List;

public record TerminalSnapshotResponseDTO(
        TerminalMacroDTO macro,
        List<TerminalAssetRowDTO> assets,
        List<TerminalSourceStatusDTO> sources,
        Instant generatedAt
) {}
