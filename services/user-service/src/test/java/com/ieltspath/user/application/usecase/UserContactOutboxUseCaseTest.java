package com.ieltspath.user.application.usecase;

import com.ieltspath.events.user.UserEmailVerificationStateV1;
import com.ieltspath.user.application.command.CreateUserCommand;
import com.ieltspath.user.application.command.UpdateUserCommand;
import com.ieltspath.user.application.port.UserLock;
import com.ieltspath.user.domain.aggregate.Role;
import com.ieltspath.user.domain.aggregate.User;
import com.ieltspath.user.domain.repository.RoleRepository;
import com.ieltspath.user.domain.repository.UserRepository;
import com.ieltspath.user.domain.vo.Email;
import com.ieltspath.user.domain.vo.PhoneNumber;
import com.ieltspath.user.domain.vo.RoleName;
import com.ieltspath.user.domain.vo.UserStatus;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserContactOutboxUseCaseTest {

    @Test
    void createExaminerAccountEnqueuesContactEventToOutbox() {
        UserRepository userRepository = mock(UserRepository.class);
        RoleRepository roleRepository = mock(RoleRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        PasswordPolicyService passwordPolicy = mock(PasswordPolicyService.class);
        UserNoticeOutbox notices = mock(UserNoticeOutbox.class);

        Role examinerRole = new Role(UUID.randomUUID(), RoleName.EXAMINER, "Examiner", LocalDateTime.now(), LocalDateTime.now());
        UUID savedId = UUID.randomUUID();
        when(userRepository.existsByEmail("examiner-new@ielts.demo")).thenReturn(false);
        when(passwordEncoder.encode(any())).thenReturn("hashed");
        when(roleRepository.findByNames(Set.of("EXAMINER"))).thenReturn(List.of(examinerRole));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            return User.restore(savedId, u.getEmail(), u.getPasswordHash(), u.getFullName(), u.getPhoneNumber(),
                    u.getStatus(), u.getRoles(), LocalDateTime.now(), LocalDateTime.now(), null, null, null, false);
        });

        CreateUserUseCase useCase = new CreateUserUseCase(userRepository, roleRepository, passwordEncoder, passwordPolicy);
        useCase.setNotices(notices);

        useCase.execute(new CreateUserCommand("examiner-new@ielts.demo", "StrongPass1!", "Giám khảo Mới",
                null, Set.of("EXAMINER"), UUID.randomUUID()));

        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);
        verify(notices).enqueue(any(UUID.class), eq(savedId), eq(UserEmailVerificationStateV1.EVENT_TYPE), payloadCaptor.capture());
        UserEmailVerificationStateV1 event = (UserEmailVerificationStateV1) payloadCaptor.getValue();
        assertEquals(savedId, event.userId());
        assertEquals("examiner-new@ielts.demo", event.email());
        assertEquals("Giám khảo Mới", event.displayName());
    }

    @Test
    void updateUserFullNameEnqueuesUpdatedContactEventToOutbox() {
        UserRepository userRepository = mock(UserRepository.class);
        UserLock userLock = mock(UserLock.class);
        UserNoticeOutbox notices = mock(UserNoticeOutbox.class);

        UUID userId = UUID.randomUUID();
        Role examinerRole = new Role(UUID.randomUUID(), RoleName.EXAMINER, "Examiner", LocalDateTime.now(), LocalDateTime.now());
        User existing = User.restore(userId, new Email("examiner@ielts.demo"), "hash", "Tên Cũ",
                PhoneNumber.parse(null), UserStatus.ACTIVE, Set.of(examinerRole), LocalDateTime.now(), LocalDateTime.now(),
                LocalDateTime.now(), null, null, false);
        when(userRepository.findById(userId)).thenReturn(Optional.of(existing));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateUserUseCase useCase = new UpdateUserUseCase(userRepository, userLock);
        useCase.setNotices(notices);

        useCase.execute(new UpdateUserCommand(userId, "Tên Mới", null));

        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);
        verify(notices).enqueue(any(UUID.class), eq(userId), eq(UserEmailVerificationStateV1.EVENT_TYPE), payloadCaptor.capture());
        UserEmailVerificationStateV1 event = (UserEmailVerificationStateV1) payloadCaptor.getValue();
        assertEquals("Tên Mới", event.displayName());
        assertEquals("examiner@ielts.demo", event.email());
    }
}
