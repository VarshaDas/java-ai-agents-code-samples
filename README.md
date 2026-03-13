# Spring AI Chat Sample for AWS Amazon Bedrock

This sample demonstrates how to build a chat application using [Spring AI](https://spring.io/projects/spring-ai) with [Amazon Bedrock](https://aws.amazon.com/bedrock/) as the model provider.

This sample works with **Amazon Bedrock**.

## Prerequisites

- Java 21+
- Maven 3.9+
- AWS account with Amazon Bedrock access enabled
- AWS credentials configured (via environment variables, `.env` file, or AWS CLI)

## Getting Started

1. Clone the repository
2. Copy `.env.example` to `.env` and add your AWS credentials:
   ```bash
   cp .env.example .env
   ```
3. Run the application:
   ```bash
   ./mvnw spring-boot:run
   ```
4. Test the chat endpoint:
   ```bash
   curl "http://localhost:8081/api/chat?message=Hello"
   ```

## License

This library is licensed under the MIT-0 License. See the [LICENSE](LICENSE) file.
