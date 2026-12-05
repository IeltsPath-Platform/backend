package com.ieltspath.user.infrastructure.persistence.mapper;

import com.ieltspath.user.domain.aggregate.Role;
import com.ieltspath.user.domain.aggregate.User;
import com.ieltspath.user.domain.vo.Email;
import com.ieltspath.user.domain.vo.PhoneNumber;
import com.ieltspath.user.infrastructure.persistence.entity.RoleJpaEntity;
import com.ieltspath.user.infrastructure.persistence.entity.UserJpaEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.HashSet;
import java.util.Set;

@Mapper(componentModel = "spring", uses = RoleMapper.class)
public interface UserMapper {
    default User toDomain(UserJpaEntity entity) {
        if (entity == null) return null;
        return User.restore(entity.getId(), toEmail(entity.getEmail()), entity.getPasswordHash(), entity.getFullName(),
                toPhoneNumber(entity.getPhoneNumber()), entity.getStatus(), toRoles(entity.getRoles()),
                entity.getCreatedAt(), entity.getUpdatedAt(), entity.getEmailVerifiedAt(),
                entity.getPasswordClearedAt(), entity.getDeletedAt(), entity.isRootAdmin());
    }

    @Mapping(target = "name", expression = "java(com.ieltspath.user.domain.vo.RoleName.from(entity.getName()))")
    Role toRole(RoleJpaEntity entity);

    default Set<Role> toRoles(Set<RoleJpaEntity> entities) {
        if (entities == null) return new HashSet<>();
        Set<Role> roles = new HashSet<>();
        entities.forEach(entity -> roles.add(toRole(entity)));
        return roles;
    }

    @Mapping(target = "email", source = "email")
    @Mapping(target = "phoneNumber", source = "phoneNumber")
    UserJpaEntity toEntity(User user);

    default Email toEmail(String value) {
        return new Email(value);
    }

    default String fromEmail(Email email) {
        return email == null ? null : email.value();
    }

    default PhoneNumber toPhoneNumber(String value) {
        return new PhoneNumber(value);
    }

    default String fromPhoneNumber(PhoneNumber phoneNumber) {
        return phoneNumber == null ? null : phoneNumber.value();
    }
}
