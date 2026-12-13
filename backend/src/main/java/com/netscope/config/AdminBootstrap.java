package com.netscope.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.JdbcUserDetailsManager;
import org.springframework.stereotype.Component;

@Component
public class AdminBootstrap implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    private final JdbcUserDetailsManager users;
    private final PasswordEncoder encoder;
    private final String bootstrapUsername;
    private final String bootstrapPassword;

    public AdminBootstrap(JdbcTemplate jdbc, JdbcUserDetailsManager users, PasswordEncoder encoder,
            @Value("${netscope.auth.bootstrap.username:}") String username,
            @Value("${netscope.auth.bootstrap.password:}") String password) {
        this.jdbc = jdbc;
        this.users = users;
        this.encoder = encoder;
        this.bootstrapUsername = username == null ? "" : username.trim();
        this.bootstrapPassword = password == null ? "" : password;
    }

    @Override
    public void run(ApplicationArguments args) {
        Integer count = jdbc.queryForObject("select count(*) from users", Integer.class);
        if (count != null && count > 0) return;
        if (bootstrapUsername.isBlank() || bootstrapPassword.length() < 16) {
            throw new IllegalStateException("A clean NetScope database requires NETSCOPE_ADMIN_USERNAME and a NETSCOPE_ADMIN_PASSWORD of at least 16 characters.");
        }
        try {
            users.createUser(User.withUsername(bootstrapUsername)
                    .password(encoder.encode(bootstrapPassword))
                    .roles("ADMIN")
                    .build());
        } catch (DuplicateKeyException race) {
            if (jdbc.queryForObject("select count(*) from users", Integer.class) == 0) throw race;
        }
    }
}
