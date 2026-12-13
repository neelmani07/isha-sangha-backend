package com.ishaworld.user.controller;

import com.ishaworld.common.api.ApiResponse;
import com.ishaworld.security.AuthenticatedUser;
import com.ishaworld.user.service.AccountDeletionService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in member's own account. */
@RestController
@RequestMapping("/api/v1/me/account")
public class MyAccountController {

    private final AccountDeletionService accountDeletionService;

    public MyAccountController(AccountDeletionService accountDeletionService) {
        this.accountDeletionService = accountDeletionService;
    }

    /** Deletes the account and everything the member added. Cannot be undone. */
    @DeleteMapping
    ApiResponse<Void> delete(@AuthenticationPrincipal AuthenticatedUser user) {
        accountDeletionService.deleteAccount(user.id());
        return ApiResponse.success(null);
    }
}
