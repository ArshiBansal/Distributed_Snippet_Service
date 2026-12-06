package com.distributedsnippetservice.account;

public record AuthResponse(String token, AccountView user) {
}
