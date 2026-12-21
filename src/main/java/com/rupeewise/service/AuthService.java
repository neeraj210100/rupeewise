package com.rupeewise.service;

import com.rupeewise.domain.User;
import com.rupeewise.dto.Dtos.*;
import com.rupeewise.repo.UserRepository;
import com.rupeewise.security.JwtService;
import com.rupeewise.web.NotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;

@Service
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    // Real BCrypt hash compared against when the email is unknown, so response time doesn't reveal account existence.
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.dummyHash = encoder.encode("not-a-real-password");
    }

    public AuthResponse register(RegisterRequest r) {
        String email = r.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
        try {
            User u = users.save(new User(r.name().trim(), email, encoder.encode(r.password())));
            return response(u);
        } catch (DataIntegrityViolationException e) { // race between check and insert
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists");
        }
    }

    public AuthResponse login(LoginRequest r) {
        String email = r.email().trim().toLowerCase(Locale.ROOT);
        User u = users.findByEmail(email).orElse(null);
        boolean ok = encoder.matches(r.password(), u != null ? u.getPasswordHash() : dummyHash);
        if (u == null || !ok) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }
        return response(u);
    }

    public UserDto me(long userId) {
        User u = users.findById(userId).orElseThrow(() -> new NotFoundException("User"));
        return new UserDto(u.getId(), u.getName(), u.getEmail());
    }

    private AuthResponse response(User u) {
        return new AuthResponse(jwt.generate(u.getId(), u.getEmail()), new UserDto(u.getId(), u.getName(), u.getEmail()));
    }
}
