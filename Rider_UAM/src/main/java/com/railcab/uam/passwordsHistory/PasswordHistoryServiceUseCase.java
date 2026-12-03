package com.railcab.uam.passwordsHistory;

import com.railcab.uam.common.PageResult;

public interface PasswordHistoryServiceUseCase {

    record ListByUserInput(String userId, int page, int size) {}
    record ListByUserOutput(PageResult<PasswordHistory> entries) {}
    ListByUserOutput listByUser(ListByUserInput input);
}
