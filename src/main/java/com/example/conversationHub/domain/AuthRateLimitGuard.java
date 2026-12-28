package com.example.conversationHub.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "auth_rate_limit_guard")
@Getter
@Setter
@NoArgsConstructor
public class AuthRateLimitGuard {

    @Id
    @Column(name = "shard_id")
    private Integer shardId;
}
