package com.intellermatrix.tasdeeq.server.gateway.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code gateway_device.app_version}/{@code android_version} are {@code VARCHAR(50)} --
 * {@code @Size} keeps an oversized value from ever reaching the DB as an ambiguous truncation
 * error. {@code gatewayNumber} needs no such bound: {@code PhoneNumbers.normalize} already
 * rejects anything that isn't a valid Pakistani mobile number before persistence is attempted. */
public record PairRequest(
        @NotBlank String token, @NotBlank String gatewayNumber,
        @Size(max = 50) String appVersion, @Size(max = 50) String androidVersion) {
}
