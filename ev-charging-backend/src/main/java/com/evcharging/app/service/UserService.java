package com.evcharging.app.service;

import com.evcharging.app.domain.entity.User;
import com.evcharging.app.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional
    public LoginUserResult loginByOpenId(String openId, String nickname, String avatarUrl) {
        Optional<User> existing = userRepository.findByOpenId(openId);
        if (existing.isPresent()) {
            User user = existing.get();
            boolean changed = false;
            if (nickname != null && !nickname.isBlank() && !nickname.equals(user.getNickname())) {
                user.setNickname(nickname);
                changed = true;
            }
            if (avatarUrl != null && !avatarUrl.isBlank() && !avatarUrl.equals(user.getAvatarUrl())) {
                user.setAvatarUrl(avatarUrl);
                changed = true;
            }
            return new LoginUserResult(changed ? userRepository.save(user) : user, false);
        }

        User user = new User();
        user.setOpenId(openId);
        user.setNickname(nickname != null && !nickname.isBlank() ? nickname : "用户" + openId.substring(0, 4));
        user.setAvatarUrl(avatarUrl);
        user.setBalance(new BigDecimal("200.00"));
        user.setCreateTime(LocalDateTime.now());
        return new LoginUserResult(userRepository.save(user), true);
    }

    public User getUserById(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("用户不存在: " + userId));
    }

    @Transactional
    public User bindPhone(Long userId, String phoneNumber) {
        if (phoneNumber == null || phoneNumber.isBlank()) {
            throw new RuntimeException("手机号不能为空");
        }
        User user = getUserById(userId);
        user.setPhone(phoneNumber);
        return userRepository.save(user);
    }

    @Transactional
    public User recharge(Long userId, BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new RuntimeException("充值金额必须大于 0");
        }
        User user = getUserById(userId);
        user.setBalance(user.getBalance().add(amount));
        return userRepository.save(user);
    }

    @Transactional
    public void deductBalance(Long userId, BigDecimal amount) {
        User user = getUserById(userId);
        if (user.getBalance().compareTo(amount) < 0) {
            throw new RuntimeException("余额不足");
        }
        user.setBalance(user.getBalance().subtract(amount));
        userRepository.save(user);
    }

    public record LoginUserResult(User user, boolean newUser) {
    }
}
