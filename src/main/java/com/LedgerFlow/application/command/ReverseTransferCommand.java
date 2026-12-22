package com.LedgerFlow.application.command;

import java.util.UUID;

public record ReverseTransferCommand(UUID transferId) {}
