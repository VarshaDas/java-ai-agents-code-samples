#!/bin/bash
# ============================================================
# Deploy Spring AI Chat + RAG app to Amazon Bedrock AgentCore
# ============================================================
# Usage: ./deploy-agentcore.sh
#
# Prerequisites:
#   - AWS CLI v2 configured with appropriate permissions
#   - Finch (or Docker) installed
#   - ECR repository created (see Step 1)
# ============================================================

set -euo pipefail

# ---- Configuration (update these) ----
AWS_REGION="us-east-1"
ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
APP_NAME="bedrock_chat_rag"
ECR_REPO_NAME="bedrock-chat-rag"
ECR_URI="${ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com/${ECR_REPO_NAME}"
IMAGE_TAG="agentcore"

echo "Account: ${ACCOUNT_ID}"
echo "Region:  ${AWS_REGION}"
echo "ECR URI: ${ECR_URI}"

# ---- Step 1: Create ECR repository (skip if exists) ----
echo ""
echo "=== Step 1: Creating ECR repository ==="
aws ecr describe-repositories --repository-names "${ECR_REPO_NAME}" --region "${AWS_REGION}" 2>/dev/null \
  || aws ecr create-repository --repository-name "${ECR_REPO_NAME}" --region "${AWS_REGION}" --no-cli-pager

# ---- Step 2: Login to ECR ----
echo ""
echo "=== Step 2: Logging in to ECR ==="
aws ecr get-login-password --region "${AWS_REGION}" \
  | finch login --username AWS --password-stdin "${ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com"

# ---- Step 3: Build & push ARM64 image ----
echo ""
echo "=== Step 3: Building and pushing ARM64 image ==="
finch build --platform linux/arm64 -t "${ECR_URI}:${IMAGE_TAG}" .
finch push "${ECR_URI}:${IMAGE_TAG}"

# ---- Step 4: Create AgentCore Runtime ----
echo ""
echo "=== Step 4: Creating AgentCore Runtime ==="

# NOTE: Update the role ARN to match your account's AgentCore execution role
ROLE_ARN="arn:aws:iam::${ACCOUNT_ID}:role/${ECR_REPO_NAME}-agentcore-role"

RUNTIME_RESPONSE=$(aws bedrock-agentcore-control create-agent-runtime \
  --agent-runtime-name "${APP_NAME}" \
  --role-arn "${ROLE_ARN}" \
  --agent-runtime-artifact "{\"containerConfiguration\":{\"containerUri\":\"${ECR_URI}:${IMAGE_TAG}\"}}" \
  --environment-variables '{"SPRING_AI_BEDROCK_AWS_REGION": "ap-south-1", "SERVER_PORT": "8080"}' \
  --network-configuration '{"networkMode": "PUBLIC"}' \
  --region "${AWS_REGION}" \
  --no-cli-pager)

RUNTIME_ID=$(echo "${RUNTIME_RESPONSE}" | jq -r '.agentRuntimeId')
echo "Runtime ID: ${RUNTIME_ID}"

# ---- Step 5: Wait for runtime to be ready ----
echo ""
echo "=== Step 5: Waiting for runtime to be ready (3-5 min) ==="
while true; do
  STATUS=$(aws bedrock-agentcore-control get-agent-runtime \
    --agent-runtime-id "${RUNTIME_ID}" \
    --region "${AWS_REGION}" \
    --query 'status' --output text --no-cli-pager)
  echo "  Status: ${STATUS}"
  if [ "${STATUS}" = "READY" ]; then
    echo "Runtime is ready!"
    break
  fi
  if [ "${STATUS}" = "FAILED" ]; then
    echo "Runtime failed. Check CloudWatch logs."
    exit 1
  fi
  sleep 15
done

# ---- Step 6: Get endpoint ----
echo ""
echo "=== Step 6: Getting endpoint ==="
ENDPOINT=$(aws bedrock-agentcore-control get-agent-runtime \
  --agent-runtime-id "${RUNTIME_ID}" \
  --region "${AWS_REGION}" \
  --query 'agentRuntimeEndpoint' --output text --no-cli-pager)

echo ""
echo "============================================"
echo "  Deployment complete!"
echo "  Runtime ID: ${RUNTIME_ID}"
echo "  Endpoint:   ${ENDPOINT}"
echo "============================================"
echo ""
echo "Test with:"
echo "  curl -X POST ${ENDPOINT}/invocations \\"
echo "    -H 'Content-Type: application/json' \\"
echo "    -d '{\"prompt\": \"What are the unicorn rental prices?\"}' \\"
echo "    --no-buffer"
