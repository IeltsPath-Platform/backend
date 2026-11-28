package com.ieltspath.community.application.result;
import java.util.UUID;
import java.math.BigDecimal;
public record PublicProfile(UUID id,String displayName,String avatarUrl,String bio,BigDecimal targetBand,Integer streak) {
 public static PublicProfile anonymous(UUID id) { return new PublicProfile(id,"Học viên",null,null,null,null); }
 public static PublicProfile deleted(UUID id) { return new PublicProfile(id,"Người dùng đã xóa",null,null,null,null); }
 /** The same profile with the streak and target band Learning reports; {@code null} hides each one. */
 public PublicProfile withLearning(Integer streak,BigDecimal targetBand) { return new PublicProfile(id,displayName,avatarUrl,bio,targetBand,streak); }
}
