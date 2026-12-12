#!/bin/bash
set -euo pipefail

put_secure_parameter() {
  local parameter_name="${1:?Parameter 이름이 필요합니다.}"
  local kms_key_id="${2:?KMS Key ID가 필요합니다.}"
  local parameter_value

  parameter_value="$(cat)"

  # Standard 등급은 값이 4096자를 넘으면 저장 자체가 실패한다(.env에 큰 값인
  # FIREBASE_SERVICE_ACCOUNT_JSON이 추가된 이후로 한도를 넘김). Intelligent-Tiering은
  # 작을 땐 Standard로 저장해 비용을 그대로 두고, 한도를 넘을 때만 자동으로 Advanced로
  # 올려 저장하므로 수동으로 등급을 관리할 필요가 없다.
  aws ssm put-parameter \
    --name "$parameter_name" \
    --value "$parameter_value" \
    --type SecureString \
    --key-id "$kms_key_id" \
    --tier Intelligent-Tiering \
    --overwrite > /dev/null
}

write_secure_parameter_to_file() {
  local parameter_name="${1:?Parameter 이름이 필요합니다.}"
  local output_file="${2:?출력 파일 경로가 필요합니다.}"
  local aws_region="${3:?AWS Region이 필요합니다.}"
  local temp_file

  umask 077
  mkdir -p "$(dirname "$output_file")"
  temp_file="$(mktemp "${output_file}.XXXXXX")"

  if ! aws ssm get-parameter \
    --region "$aws_region" \
    --name "$parameter_name" \
    --with-decryption \
    --query 'Parameter.Value' \
    --output text > "$temp_file"; then
    rm -f "$temp_file"
    return 1
  fi

  chmod 600 "$temp_file"
  mv "$temp_file" "$output_file"
}
