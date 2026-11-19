package ru.itmo.highload_ml.registry.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import ru.itmo.highload_ml.security.ReactiveApiSecurity;

@Configuration(proxyBeanMethods = false)
@Import(ReactiveApiSecurity.class)
public class SecurityConfig { }
