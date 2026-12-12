package com.ieltspath.user.application.usecase;

import com.ieltspath.events.user.UserEmailVerificationStateV1;
import com.ieltspath.user.application.command.UpdateUserCommand;
import com.ieltspath.user.domain.aggregate.User;
import com.ieltspath.user.domain.exception.PhoneAlreadyExistsException;
import com.ieltspath.user.domain.exception.UserNotFoundException;
import com.ieltspath.user.domain.repository.UserRepository;
import com.ieltspath.user.domain.vo.PhoneNumber;
import com.ieltspath.user.application.port.UserLock;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UpdateUserUseCase {
    private final UserRepository userRepository;
    private final UserLock userLock;

    private UserNoticeOutbox notices;

    @Autowired(required = false)
    void setNotices(UserNoticeOutbox notices) { this.notices = notices; }

    @Transactional
    public User execute(UpdateUserCommand command) {
        // Lock before the first read: a copy loaded earlier stays cached in this transaction, and saving it after a
        // concurrent account deletion would write the old email, password and status back.
        userLock.lock(command.userId());
        User user = userRepository.findById(command.userId())
                .orElseThrow(() -> new UserNotFoundException("Không tìm thấy người dùng."));
        PhoneNumber phoneNumber = PhoneNumber.parse(command.phoneNumber());
        if (phoneNumber.value() != null && userRepository.existsByPhoneNumberAndIdNot(phoneNumber.value(), command.userId())) {
            throw new PhoneAlreadyExistsException("Số điện thoại đã tồn tại: " + phoneNumber.value());
        }
        String previousFullName = user.getFullName();
        user.updateProfile(command.fullName(), phoneNumber);
        User saved = userRepository.save(user);
        if (notices != null && saved.getEmail() != null && !Objects.equals(previousFullName, saved.getFullName())) {
            UUID stateId = UUID.randomUUID();
            notices.enqueue(stateId, saved.getId(), UserEmailVerificationStateV1.EVENT_TYPE,
                    new UserEmailVerificationStateV1(stateId, UserEmailVerificationStateV1.EVENT_TYPE, Instant.now(),
                            saved.getId(), saved.isEmailVerified(), saved.getEmail().value(), saved.getFullName()));
        }
        return saved;
    }
}
