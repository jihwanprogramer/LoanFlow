# LoanFlow

**Cursor AI Agent와 함께 설계하고 구현한 Spring Boot 기반 대출 신청 REST API**

LoanFlow는 고객 등록부터 대출 신청, 심사 진행, 심사 결과 처리 및 신청 취소까지의 과정을 관리하는 백엔드 프로젝트입니다.

단순한 CRUD 구현에 그치지 않고, 실제 대출 업무에서 고려해야 할 데이터 무결성, 개인정보 보호, 동시성 제어 및 예외 처리에 중점을 두었습니다.

또한 Cursor AI Agent를 개발 과정에 활용하여 요구사항을 세분화하고, 구현 및 오류 분석 과정을 효율화했습니다. AI가 생성한 코드를 그대로 사용하는 것이 아니라 개발자가 설계 방향과 작업 범위를 결정하고, 결과물을 검토한 뒤 적용하는 방식으로 진행했습니다.

- **개발 형태:** 개인 프로젝트
- **담당 역할:** 백엔드 설계 및 구현, 테스트, AWS 배포
- **개발 환경:** Spring Boot, Java, MySQL, Docker, AWS
- **AI 개발 도구:** Cursor AI Agent

---

## 1. 프로젝트 개요

### 프로젝트 목적

대출 신청 업무를 API로 관리할 수 있는 백엔드 시스템을 구현하는 것을 목표로 했습니다.

고객 정보를 등록하고 대출 신청을 생성한 뒤, 심사 상태를 변경하고 심사 결과를 처리하는 전체 흐름을 설계했습니다.

이 과정에서 다음과 같은 문제를 중점적으로 다뤘습니다.

- 동일한 고객 정보가 중복 등록되는 문제
- 개인정보가 평문으로 저장될 때 발생할 수 있는 보안 문제
- 여러 요청이 동시에 들어올 때 발생할 수 있는 상태 변경 충돌
- 잘못된 요청이나 업무 규칙 위반에 대한 예외 처리
- 개발 환경과 배포 환경 간의 설정 차이

### 주요 기능

| 구분 | 기능 |
|---|---|
| 고객 관리 | 고객 등록 및 조회 |
| 대출 신청 | 대출 신청 등록 및 조회 |
| 신청 관리 | 고객별 대출 신청 내역 조회 |
| 심사 관리 | 심사 시작 및 심사 결과 처리 |
| 신청 취소 | 신청 상태에 따른 취소 처리 |
| 개인정보 보호 | AES-256-GCM 암호화 및 HMAC-SHA256 |
| 동시성 제어 | Pessimistic Lock을 활용한 데이터 충돌 방지 |
| API 문서화 | Swagger UI 및 OpenAPI |
| 테스트 | 단위 테스트, 통합 테스트, 동시성 테스트 |
| 배포 | Docker, AWS ECR, ECS Fargate, ALB, RDS |

---

## 2. 기술 스택

### Backend

- Java 17
- Spring Boot 4.1.2
- Spring Data JPA
- Spring Security
- Hibernate
- Bean Validation
- Gradle

### Database

- MySQL 8.0.41 (Docker Compose 개발 환경)
- MySQL 8.4.11 (AWS RDS 배포 환경)
- H2 Database (테스트 환경)

### API Documentation

- Springdoc OpenAPI 3.0.0
- Swagger UI

### Infrastructure & Deployment

- Docker
- Docker Compose
- AWS ECR
- AWS ECS Fargate
- AWS Application Load Balancer
- AWS RDS
- AWS CloudWatch

### AI-Assisted Development

- Cursor AI Agent

---

## 3. 시스템 아키텍처

### 애플리케이션 구조

```mermaid
flowchart TB
    Client["Client"]
    Controller["Controller"]
    Security["Spring Security"]
    Service["Service"]
    Repository["Repository"]
    DB[("MySQL")]

    Client --> Security
    Security --> Controller
    Controller --> Service
    Service --> Repository
    Repository --> DB
```

클라이언트의 HTTP 요청은 Spring Security를 거쳐 Controller에 전달됩니다. Controller는 요청 데이터를 검증하고 Service에 업무 처리를 위임합니다.

Service에서는 대출 신청 상태와 업무 규칙을 검증하며, Repository를 통해 데이터베이스에 접근합니다.

### AWS 배포 구조

```mermaid
flowchart TB
    Client["External Client"]
    ALB["Application Load Balancer"]
    ECS["ECS Fargate"]
    ECR["Amazon ECR"]
    RDS[("Amazon RDS MySQL")]
    CW["CloudWatch Logs"]

    Client --> ALB
    ALB --> ECS
    ECR --> ECS
    ECS --> RDS
    ECS --> CW
```

Docker 이미지를 Amazon ECR에 저장하고, ECS Fargate에서 이미지를 가져와 애플리케이션을 실행하도록 구성했습니다.

외부 요청은 Application Load Balancer를 통해 ECS 서비스로 전달되며, 데이터는 RDS에 저장됩니다. 애플리케이션 실행 로그는 CloudWatch에서 확인할 수 있습니다.

---

## 4. 핵심 구현 내용

### 4-1. 대출 신청 상태 관리

대출 신청은 단순히 데이터를 등록하고 수정하는 방식이 아니라, 업무 진행 단계에 따라 허용되는 상태 변경을 제한하도록 구현했습니다.

#### 신청 상태

| 상태 | 설명 |
|---|---|
| SUBMITTED | 대출 신청 완료 |
| UNDER_REVIEW | 심사 진행 중 |
| APPROVED | 승인 |
| REJECTED | 거절 |
| SUPPLEMENT_REQUESTED | 추가 서류 요청 |
| CANCELLED | 신청 취소 |

#### 상태 전이

```mermaid
stateDiagram-v2
    [*] --> SUBMITTED
    SUBMITTED --> UNDER_REVIEW: 심사 시작
    SUBMITTED --> CANCELLED: 신청 취소
    UNDER_REVIEW --> APPROVED: 승인
    UNDER_REVIEW --> REJECTED: 거절
    UNDER_REVIEW --> SUPPLEMENT_REQUESTED: 보완 요청
    SUPPLEMENT_REQUESTED --> UNDER_REVIEW: 심사 재개
```

상태 변경은 Service 계층에서 관리하도록 구성했습니다.

현재 상태에서 허용되지 않는 요청은 예외로 처리하여 잘못된 상태 변경이 발생하지 않도록 했습니다.

### 4-2. 개인정보 암호화

고객의 주민등록번호는 민감한 개인정보이므로 데이터베이스에 평문으로 저장하지 않도록 구현했습니다.

**적용 기술**

- AES-256-GCM
- HMAC-SHA256

**처리 방식**

1. 고객 등록 요청에서 주민등록번호를 전달받습니다.
2. AES-256-GCM을 사용해 주민등록번호를 암호화합니다.
3. 중복 확인을 위한 HMAC-SHA256 값을 생성합니다.
4. 암호문과 HMAC 값을 데이터베이스에 저장합니다.
5. 조회 응답에서는 주민등록번호를 마스킹하여 반환합니다.

**저장 구조**

| 필드 | 용도 |
|---|---|
| residentRegistrationNumberEncrypted | 암호화된 주민등록번호 |
| residentRegistrationNumberHmac | 중복 확인용 HMAC 값 |

암호문과 HMAC 값을 분리하여 저장함으로써 개인정보 보호와 중복 등록 방지를 함께 고려했습니다.

또한 HMAC 필드에 UNIQUE 제약 조건을 적용하여 동일한 주민등록번호가 중복 등록되지 않도록 했습니다.

### 4-3. 동시성 제어

대출 신청 취소, 심사 시작, 심사 결과 처리 과정에서 여러 요청이 동시에 발생하면 동일한 데이터에 대한 상태 변경 충돌이 발생할 수 있습니다.

이를 방지하기 위해 JPA의 비관적 락(Pessimistic Lock)을 적용했습니다.

**적용 대상**

- 대출 신청 취소
- 심사 시작
- 심사 결과 처리

Repository에서 `PESSIMISTIC_WRITE`를 사용해 대상 데이터를 조회하고, 트랜잭션이 진행되는 동안 해당 데이터에 대한 다른 쓰기 요청이 동시에 처리되지 않도록 구성했습니다.

이를 통해 동시에 들어오는 요청으로 인해 신청 상태가 잘못 변경되는 상황을 방지하도록 했습니다.

### 4-4. 예외 처리 및 데이터 검증

잘못된 입력과 업무 규칙 위반을 일관된 방식으로 처리하기 위해 공통 예외 처리 구조를 구성했습니다.

**적용 내용**

- Bean Validation을 이용한 요청 데이터 검증
- 잘못된 요청에 대한 예외 처리
- 존재하지 않는 고객 및 대출 신청 조회 처리
- 중복 고객 등록 방지
- 허용되지 않는 대출 신청 상태 변경 방지
- 공통 ErrorResponse를 통한 오류 응답 형식 통일
- 데이터베이스 UNIQUE 제약 조건 위반에 대한 예외 처리

특히 중복 등록은 사전 조회만으로 처리하지 않고, 데이터베이스 UNIQUE 제약 조건을 함께 사용하여 동시 요청 상황에서도 중복 데이터가 저장되지 않도록 고려했습니다.

---

## 5. API 명세

Swagger UI를 통해 API 명세를 확인하고 요청을 테스트할 수 있도록 구성했습니다.

### Customer API

| Method | Endpoint | 설명 |
|---|---|---|
| POST | `/api/customers` | 고객 등록 |
| GET | `/api/customers/{customerId}` | 고객 단건 조회 |
| GET | `/api/customers?page=&size=` | 고객 목록 조회 |

**고객 등록 요청 예시**

```json
{
  "name": "홍길동",
  "residentRegistrationNumber": "9001011234567",
  "annualIncome": 50000000,
  "phoneNumber": "01012345678",
  "email": "test@example.com"
}
```

※ 실제 테스트용 예시 데이터이며 실제 개인정보가 아닙니다.

### Loan Application API

| Method | Endpoint | 설명 |
|---|---|---|
| POST | `/api/loan-applications` | 대출 신청 등록 |
| GET | `/api/loan-applications/{applicationId}` | 대출 신청 단건 조회 |
| GET | `/api/customers/{customerId}/loan-applications` | 고객별 대출 신청 조회 |
| DELETE | `/api/loan-applications/{applicationId}` | 대출 신청 취소 |
| POST | `/api/loan-applications/{applicationId}/review` | 심사 시작 |
| POST | `/api/loan-applications/{applicationId}/result` | 심사 결과 처리 |

**심사 결과 요청 예시**

```json
{
  "result": "APPROVED"
}
```

심사 결과는 다음 값으로 처리합니다.

- `APPROVED`
- `REJECTED`
- `SUPPLEMENT_REQUESTED`

### API Documentation

| 구분 | URL |
|---|---|
| Swagger UI | `/swagger-ui/index.html` |
| OpenAPI JSON | `/v3/api-docs` |

`/api/**` 경로는 HTTP Basic 인증을 적용하도록 구성했으며, Swagger 및 OpenAPI 문서 경로는 별도로 접근할 수 있도록 설정했습니다.

---

## 6. Cursor AI Agent를 활용한 개발 프로세스

LoanFlow 개발 과정에서 Cursor AI Agent를 활용해 요구사항 분석부터 구현, 테스트, 오류 분석까지의 반복 작업을 효율화했습니다.

단순히 코드를 자동 생성하는 방식이 아니라, 개발자가 먼저 요구사항과 설계 방향을 정의하고 AI Agent가 수행할 작업 범위를 구체화하도록 활용했습니다.

AI가 생성한 코드는 프로젝트 구조와 업무 규칙에 맞는지 직접 검토한 후 적용했습니다.

### 6-1. 요구사항 분석 및 작업 분해

기능을 한 번에 구현하도록 요청하는 대신, 요구사항을 작은 작업 단위로 나누어 진행했습니다.

**활용 방식**

- 기능 요구사항을 세부 작업으로 분리
- Controller, Service, Repository 등 계층별 작업 범위 정리
- 구현 순서와 선행 작업 확인
- 수정이 필요한 파일과 영향 범위 검토
- 작업별 완료 조건 구체화

이를 통해 기능 구현 과정에서 작업 범위가 불필요하게 확대되는 것을 줄이고, 각 단계의 결과를 확인하면서 진행했습니다.

### 6-2. 코드 구현 및 리팩터링 보조

Cursor AI Agent를 활용해 반복적인 코드 작성과 기존 코드의 수정 방향을 검토했습니다.

**활용 영역**

- REST API Controller 및 Service 구현 보조
- JPA Repository 메서드 작성 보조
- DTO 및 요청 데이터 검증 구조 검토
- 예외 처리 코드 작성 보조
- 테스트 코드 작성 및 보완
- 기존 프로젝트 구조를 고려한 코드 수정

생성된 코드는 그대로 반영하지 않고 기존 설계와 일치하는지, 불필요한 코드 변경이 없는지 확인한 후 적용했습니다.

### 6-3. 오류 분석 및 문제 해결

개발 및 배포 과정에서 발생한 오류를 분석할 때 Cursor AI Agent를 활용했습니다.

**활용 방식**

1. 빌드 및 실행 과정에서 발생한 오류 메시지와 로그 확인
2. 오류가 발생한 코드와 관련 설정 확인
3. AI Agent를 활용해 원인과 해결 방향 검토
4. 제안된 수정 사항을 프로젝트 환경에 맞게 검토
5. 수정 후 재빌드 및 실제 실행 결과 확인

AI가 제시한 해결책을 그대로 적용하는 것이 아니라, 실제 오류가 해결되었는지 확인한 뒤 다음 작업으로 진행했습니다.

### 6-4. AI 활용과 개발자 역할 구분

| 개발 단계 | 개발자가 담당한 역할 | Cursor AI Agent 활용 |
|---|---|---|
| 요구사항 분석 | 기능과 업무 규칙 정의 | 요구사항 분해 및 누락 사항 검토 |
| 설계 | 데이터 구조와 처리 흐름 결정 | 설계 대안 검토 |
| 구현 | 최종 코드와 구조 판단 | 코드 작성 및 수정 보조 |
| 테스트 | 테스트 결과와 정상 동작 판단 | 테스트 코드 작성 및 보완 |
| 오류 해결 | 원인 확인 및 최종 수정 판단 | 로그 분석과 해결 방향 제안 |
| 배포 | AWS 환경 구성 및 배포 결과 확인 | 설정 및 오류 분석 보조 |

**활용의 핵심은 AI에게 개발의 판단을 맡기는 것이 아니라, 개발자가 요구사항과 설계 방향을 통제하면서 AI Agent를 개발 도구로 활용하는 것이었습니다.**

---

## 7. 테스트

기능이 정상적으로 동작하는지 확인하고, 예외 상황과 동시 요청에 대한 안정성을 검증하기 위해 테스트 코드를 작성했습니다.

### 테스트 범위

| 테스트 대상 | 검증 내용 |
|---|---|
| LoanApplicationServiceTest | 대출 신청 업무 로직 |
| RrnCryptoServiceTest | 주민등록번호 암호화 및 복호화 |
| CustomerControllerTest | 고객 API 요청 및 응답 |
| LoanApplicationControllerTest | 대출 신청 API 요청 및 응답 |
| SecurityConfigTest | 인증 및 접근 제어 설정 |
| CustomerApiIntegrationTest | 고객 API 통합 테스트 |
| LoanApplicationApiIntegrationTest | 대출 신청 API 통합 테스트 |
| LoanApplicationConcurrencyTest | 대출 신청 동시성 제어 |
| CustomerConcurrencyTest | 고객 중복 등록 동시성 검증 |
| LoanFlowApplicationTests | Spring Boot 애플리케이션 테스트 |
| BaseEntityAuditingTest | 생성 및 수정 시간 관리 |

### 테스트 환경

- H2 인메모리 데이터베이스
- Spring Boot Test
- JUnit 기반 테스트
- 테스트 전용 프로파일

테스트 환경과 실제 데이터베이스 환경을 분리하여 테스트 실행 시 개발 및 배포 데이터에 영향을 주지 않도록 구성했습니다.

---

## 8. Docker 및 AWS 배포

### 8-1. Docker 이미지 생성

Spring Boot 애플리케이션을 실행 가능한 JAR 파일로 빌드한 뒤 Docker 이미지로 생성했습니다.

Docker를 사용해 애플리케이션 실행 환경을 이미지로 관리하고, AWS ECS에서 동일한 이미지를 실행할 수 있도록 구성했습니다.

### 8-2. Amazon ECR

빌드한 Docker 이미지를 Amazon Elastic Container Registry에 업로드했습니다.

ECR에 저장된 이미지를 ECS 태스크에서 사용할 수 있도록 이미지 저장소를 구성했습니다.

### 8-3. Amazon ECS Fargate

ECS Fargate를 사용해 별도의 EC2 인스턴스 관리 없이 컨테이너 기반으로 Spring Boot 애플리케이션을 실행했습니다.

태스크 정의에 컨테이너 이미지, 포트 및 환경 변수를 설정하고 ECS 서비스를 통해 애플리케이션을 실행했습니다.

### 8-4. Application Load Balancer

Application Load Balancer를 통해 외부 HTTP 요청이 ECS 서비스로 전달되도록 구성했습니다.

ALB Target Group의 Health Check 경로는 `/health`로 설정했으며, 애플리케이션의 정상 실행 여부를 확인할 수 있도록 구현했습니다.

### 8-5. Amazon RDS

AWS RDS MySQL을 데이터베이스로 사용했습니다.

ECS 태스크에서 RDS에 접근할 수 있도록 데이터베이스 연결 정보와 보안 그룹을 설정했습니다.

### 8-6. CloudWatch

CloudWatch Logs를 통해 ECS 컨테이너에서 출력되는 Spring Boot 실행 로그를 확인할 수 있도록 구성했습니다.

애플리케이션 시작 과정과 데이터베이스 연결 여부를 로그로 확인하며 배포 상태를 점검했습니다.

---

## 9. 배포 과정에서 해결한 문제

### 9-1. ALB Target Group 상태가 Unused로 표시되는 문제

**문제 상황**

ECS 태스크가 정상적으로 실행되고 있었지만 ALB Target Group에서 대상 상태가 `Unused`로 표시되어 외부 요청을 전달할 수 없는 문제가 발생했습니다.

**원인 분석**

ECS 태스크가 실행되는 가용 영역과 ALB에 활성화된 서브넷의 가용 영역을 비교했습니다.

확인 결과 ECS 태스크가 배치된 가용 영역이 ALB의 네트워크 매핑에 포함되어 있지 않았습니다.

**해결 과정**

1. ECS 태스크의 네트워크 설정에서 실행 가용 영역 확인
2. ALB의 네트워크 매핑에서 활성화된 가용 영역 확인
3. ECS 태스크가 실행되는 가용 영역이 ALB에 포함되지 않은 것을 확인
4. ALB 네트워크 매핑에 해당 가용 영역의 서브넷 추가
5. Target Group 상태가 `Healthy`로 변경되는지 확인

**결과**

ALB와 ECS 태스크의 가용 영역 구성을 일치시킨 후 Target Group 상태가 `Healthy`로 변경되는 것을 확인했습니다.

### 9-2. ALB Health Check 경로에서 404 오류가 발생하는 문제

**문제 상황**

ALB Health Check 경로를 `/health`로 설정했지만 애플리케이션에 해당 경로가 구현되어 있지 않아 정상적인 상태 확인이 이루어지지 않았습니다.

초기에는 `/health` 요청에 대해 `No static resource health` 오류가 발생했습니다.

**원인 분석**

Spring Boot 애플리케이션에 `/health` 요청을 처리할 Controller가 존재하지 않았습니다.

ALB는 설정된 경로에 HTTP 요청을 보내 정상 응답을 확인하는데, 해당 경로가 없었기 때문에 Health Check가 실패했습니다.

**해결 과정**

1. Health Check 전용 Controller 구현
2. `/health` GET 요청 처리
3. 응답 형식을 JSON으로 구성
4. Gradle 빌드를 통해 애플리케이션 재빌드
5. Docker 이미지 재생성 및 ECR 업로드
6. ECS 서비스 재배포
7. ALB를 통한 외부 요청으로 정상 응답 확인

**구현 코드**

```java
@RestController
public class HealthController {

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }
}
```

**결과**

ALB를 통해 `/health`에 요청했을 때 다음과 같은 응답을 확인했습니다.

```json
{
  "status": "UP"
}
```

이를 통해 애플리케이션의 상태 확인 경로가 정상적으로 동작하는 것을 확인했습니다.

---

## 10. 실행 방법

### 10-1. 프로젝트 클론

```bash
git clone <repository-url>
cd LoanFlow
```

### 10-2. 환경 변수 설정

프로젝트 루트 경로에 `.env` 파일을 생성합니다.

```env
DB_HOST=localhost
DB_PORT=3307
DB_USERNAME=root
DB_PASSWORD=your_db_password

RRN_ENCRYPTION_KEY=your_base64_encoded_32_byte_key
RRN_HMAC_SECRET=your_hmac_secret

SECURITY_PASSWORD=your_admin_password

SPRING_PROFILES_ACTIVE=local
```

- `RRN_ENCRYPTION_KEY`: Base64로 인코딩한 32바이트 AES 키
- `RRN_HMAC_SECRET`: HMAC-SHA256에 사용할 비밀 키
- `SECURITY_PASSWORD`: 관리자 인증 비밀번호

실제 운영 환경에서는 비밀 정보를 소스 코드나 Git 저장소에 포함하지 않고 별도로 관리해야 합니다.

### 10-3. 애플리케이션 실행

Gradle Wrapper를 이용해 실행합니다.

```bash
./gradlew bootRun
```

Windows 환경에서는 다음 명령어를 사용합니다.

```powershell
.\gradlew.bat bootRun
```

기본 애플리케이션 포트는 `8080`입니다.

참고로 `bootRun`은 `.env` 파일을 자동으로 읽지 않으므로, 해당 방식으로 실행할 때는 환경 변수를 별도로 설정해야 합니다.

### 10-4. Docker Compose 실행

Docker Compose를 이용하면 애플리케이션과 MySQL을 함께 실행할 수 있습니다.

```bash
docker compose up -d --build
```

컨테이너 상태 확인:

```bash
docker compose ps
```

로그 확인:

```bash
docker compose logs -f app
```

종료:

```bash
docker compose down
```

### 포트 구성

| 서비스 | 호스트 포트 | 컨테이너 포트 |
|---|---:|---:|
| Spring Boot | 8081 | 8080 |
| MySQL | 3307 | 3306 |

Docker Compose 환경에서는 `prod` 프로파일을 사용하도록 구성했습니다.

---

## 11. 프로젝트 확인

### 로컬 환경

| 구분 | 주소 |
|---|---|
| Swagger UI | `http://localhost:8080/swagger-ui/index.html` |
| OpenAPI JSON | `http://localhost:8080/v3/api-docs` |
| Health Check | `http://localhost:8080/health` |

Docker Compose 실행 시 애플리케이션 포트는 `8081`입니다.

### AWS 배포 환경

| 구분 | 주소 |
|---|---|
| Swagger UI | [LoanFlow Swagger UI](http://loanflow-alb-1306849824.ap-northeast-2.elb.amazonaws.com/swagger-ui/index.html) |
| Health Check | [LoanFlow Health Check](http://loanflow-alb-1306849824.ap-northeast-2.elb.amazonaws.com/health) |

AWS 배포 환경에서는 `/health` 요청에 대한 `200 OK` 및 `{"status":"UP"}` 응답을 확인했습니다.

Swagger UI 접근도 확인했습니다. 다만 개별 고객 및 대출 업무 API의 AWS 환경 기능 테스트까지 완료한 것은 아닙니다.

---

## 12. 프로젝트를 통해 다룬 기술적 과제

| 기술적 과제 | 적용 내용 |
|---|---|
| 개인정보 보호 | AES-256-GCM 암호화 |
| 중복 데이터 방지 | HMAC-SHA256 및 UNIQUE 제약 조건 |
| 동시성 제어 | JPA Pessimistic Lock |
| 업무 규칙 관리 | 대출 신청 상태 전이 검증 |
| 입력값 검증 | Bean Validation |
| 예외 응답 통일 | 공통 ErrorResponse |
| API 문서화 | Springdoc OpenAPI |
| 테스트 환경 분리 | H2 및 테스트 프로파일 |
| 컨테이너화 | Docker 및 Docker Compose |
| 클라우드 배포 | AWS ECR, ECS Fargate, ALB, RDS |
| 운영 상태 확인 | Health Check 및 CloudWatch |
| AI 기반 개발 효율화 | Cursor AI Agent |

---

## 13. 프로젝트 회고

LoanFlow를 구현하면서 단순히 API가 정상적으로 동작하는 것뿐 아니라 데이터가 어떤 조건에서 변경되어야 하는지, 동시에 요청이 발생했을 때 데이터가 어떻게 보호되어야 하는지 고려하는 경험을 했습니다.

특히 대출 신청 상태 관리, 개인정보 암호화, 중복 등록 방지 및 비관적 락 적용을 통해 데이터의 정확성을 유지하기 위한 백엔드 설계의 중요성을 다뤘습니다.

또한 Docker를 이용한 컨테이너 이미지 생성부터 ECR 업로드, ECS Fargate 배포, ALB 연결 및 RDS 연동까지 직접 진행하면서 애플리케이션 개발 이후 실제 실행 환경을 구성하는 과정도 경험했습니다.

개발 과정에서는 Cursor AI Agent를 활용했습니다. 요구사항을 작은 작업 단위로 나누고, 구현 및 오류 분석을 보조하도록 활용했으며, 최종 코드와 설계의 적합성은 직접 확인했습니다.

이번 프로젝트를 통해 AI 도구를 활용하는 것 자체보다 **문제를 구체적으로 정의하고, AI가 제안한 결과를 검증하며, 실제 실행 환경에서 정상 동작하도록 완성하는 과정**이 중요하다는 점을 확인했습니다.
