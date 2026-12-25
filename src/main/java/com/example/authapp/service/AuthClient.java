package com.example.authapp.service;

import com.example.authapp.model.AuthResult;
import com.example.authapp.model.UserSession;
import com.example.authapp.model.UserSummary;

import java.util.List;

public interface AuthClient {

    void initialize();

    AuthResult login(String identifier, String password, boolean rememberMe);

    AuthResult register(String username, String email, String password);

    AuthResult restoreSession(String token);

    void logout(String token);

    List<UserSummary> findAllUsers(UserSession requester);

    void revokeUserSessions(UserSession requester, long targetUserId);
}
