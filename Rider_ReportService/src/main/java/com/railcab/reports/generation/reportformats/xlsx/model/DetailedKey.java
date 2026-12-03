package com.railcab.reports.generation.reportformats.xlsx.model;

import com.railcab.reports.constants.EnumHelper;

public record DetailedKey(
        EnumHelper.NetworkType network,
        EnumHelper.DeviceChannel device,
        EnumHelper.AcquiringType acquiring,
        EnumHelper.SettlementType settlement,
        EnumHelper.TransactionType txn
) {}
