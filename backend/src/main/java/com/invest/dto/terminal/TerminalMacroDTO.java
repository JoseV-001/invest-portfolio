package com.invest.dto.terminal;

public record TerminalMacroDTO(
        TerminalMacroIndicatorDTO selicMeta,
        TerminalMacroIndicatorDTO ipca12m,
        TerminalMacroIndicatorDTO ptaxVenda
) {}
