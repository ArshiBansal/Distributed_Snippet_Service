package com.distributedsnippetservice.account;

import java.io.Serializable;

public record AccountView(Long id, String username) implements Serializable {
    public static AccountView from(Account account) {
        return new AccountView(account.getId(), account.getUsername());
    }
}
