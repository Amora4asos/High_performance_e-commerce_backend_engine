package com.ecommerceengine.ecommerce_engine.service;

import com.ecommerceengine.ecommerce_engine.dto.LoginRequest;
import com.ecommerceengine.ecommerce_engine.dto.RegisterRequest;
import com.ecommerceengine.ecommerce_engine.model.User;
import com.ecommerceengine.ecommerce_engine.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserService {

    private final UserRepository userRepository;

    @Transactional
    public User register(RegisterRequest request) {
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new RuntimeException("اسم المستخدم مستخدم بالفعل");
        }
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new RuntimeException("البريد الإلكتروني مستخدم بالفعل");
        }

        User user = new User();
        user.setUsername(request.getUsername());
        user.setEmail(request.getEmail());
        user.setPassword(request.getPassword());
        user.setBalance(5000.0);

        User saved = userRepository.save(user);
        log.info("تم تسجيل مستخدم جديد: {}", saved.getUsername());
        return saved;
    }

    @Transactional(readOnly = true)
    public User login(LoginRequest request) {
        User user = userRepository.findByUsername(request.getUsername())
                .orElseThrow(() -> new RuntimeException("اسم المستخدم أو كلمة المرور غير صحيحة"));

        if (!user.getPassword().equals(request.getPassword())) {
            throw new RuntimeException("اسم المستخدم أو كلمة المرور غير صحيحة");
        }

        log.info("تم تسجيل دخول المستخدم: {}", user.getUsername());
        return user;
    }

    @Transactional(readOnly = true)
    public User getUserById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("المستخدم غير موجود"));
    }
}
