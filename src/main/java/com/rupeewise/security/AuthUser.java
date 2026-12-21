package com.rupeewise.security;

/** Authenticated principal resolved from the JWT. */
public record AuthUser(long id, String email) {}
