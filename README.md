# LoanFlow

**Cursor AI Agent를 활용해 설계부터 구현, 테스트, AWS 배포까지 진행한 Spring Boot 기반 대출 신청 REST API 프로젝트입니다.**

고객 등록부터 대출 신청, 심사 시작, 심사 결과 처리, 신청 취소까지 대출 업무의 기본 흐름을 구현했습니다.

단순히 API를 만드는 데 그치지 않고, 주민등록번호와 같은 개인정보 보호, 중복 데이터 방지, 동시 요청에 따른 데이터 충돌 방지, 예외 처리 및 배포 환경 구성까지 고려했습니다.

개발 과정에서는 Cursor AI Agent를 활용해 요구사항을 작은 작업 단위로 나누고, 코드 작성과 테스트 구성, 오류 분석 및 수정 작업을 보조했습니다. 생성된 결과를 그대로 적용하기보다는 프로젝트 구조와 요구사항에 맞는지 확인하고 직접 검토·수정하는 방식으로 진행했습니다.

---

## 1. Project Overview

| 항목 | 내용 |
|---|---|
| 프로젝트명 | LoanFlow |
| 프로젝트 유형 | 대출 신청 및 심사 REST API |
| 개발 형태 | 개인 프로젝트 |
| 개발 기간 | 2026.11 |
| 주요 역할 | 백엔드 설계, API 구현, 테스트, 배포 |
| AI 개발 도구 | Cursor AI Agent |
| 배포 환경 | AWS ECS Fargate |
| 주요 목표 | 대출 업무 흐름 구현 및 데이터 안정성 확보 |

### 프로젝트 핵심 지표

| 구분 | 내용 |
|---|---:|
| 개발 단계 | 5단계 |
| 테스트 클래스 | H2 11개 + MySQL Testcontainers IT 5개 |
| 주요 기술적 고려사항 | 3가지 |
| 배포 환경 | AWS ECS Fargate |
| 외부 접속 확인 | ALB `/health`, Swagger UI |

> 위 수치는 프로젝트의 구현 및 검증 범위를 나타냅니다. Cursor AI Agent 사용에 따른 개발 시간 단축률이나 생산성 향상률을 측정한 수치는 아닙니다.

### 주요 구현 내용

- 고객 등록 및 조회 API
- 대출 신청 및 상태 관리
- 심사 시작 및 심사 결과 처리
- 주민등록번호 AES-256-GCM 암호화
- HMAC-SHA256 기반 중복 확인
- 비관적 락을 활용한 동시성 제어
- 공통 예외 처리 및 입력값 검증
- Docker 기반 컨테이너 구성
- AWS ECR, ECS Fargate, ALB를 통한 배포

---

## 2. Development Process with Cursor AI Agent

이번 프로젝트에서는 Cursor AI Agent를 단순한 코드 자동완성 도구가 아니라 개발 과정 전반의 작업을 보조하는 도구로 활용했습니다.

특히 경험이 부족한 영역에서는 먼저 요구사항과 작업 범위를 구체화하고, AI가 제안한 구현 방식을 검토한 뒤 프로젝트에 적용하는 과정을 반복했습니다.

### AI 활용 개발 흐름

```mermaid
flowchart TD
    A["요구사항 정리"] --> B["작업 단위 분리"]
    B --> C["Cursor AI Agent 활용"]
    C --> D["코드 작성 및 수정"]
    D --> E["테스트 및 결과 확인"]
    E --> F{"요구사항 충족?"}
    F -->|아니오| C
    F -->|예| G["다음 작업 진행"]
    G --> H["Docker 및 AWS 배포"]
```

### 단계별 활용

| 개발 단계 | Cursor AI Agent 활용 | 개발자 역할 |
|---|---|---|
| 요구사항 분석 | 기능 및 작업 단위 정리 보조 | 업무 흐름과 구현 범위 결정 |
| 설계 | 엔티티 관계와 구현 방식 검토 | 데이터 구조와 상태 전이 기준 결정 |
| 구현 | 코드 작성 및 기존 코드 수정 보조 | 코드 검토, 수정 및 프로젝트 반영 |
| 테스트 | 테스트 코드 작성과 오류 분석 보조 | 테스트 결과 확인 및 검증 |
| 배포 | Docker 및 AWS 설정 오류 분석 보조 | 배포 환경 구성 및 실제 접속 확인 |

### AI 활용 원칙

1. 먼저 구현할 기능과 요구사항을 명확하게 정리했습니다.
2. 한 번에 전체 기능을 요청하기보다 작업을 작은 단위로 나누어 진행했습니다.
3. 생성된 코드가 기존 패키지 구조와 비즈니스 규칙에 맞는지 확인했습니다.
4. 테스트 결과와 실행 로그를 바탕으로 오류를 분석하고 수정했습니다.
5. 실제 실행 및 배포 결과를 확인한 뒤 다음 단계로 넘어갔습니다.

**핵심은 AI가 생성한 코드를 그대로 사용하는 것이 아니라, 구현 방향을 결정하고 결과를 검증하는 과정을 직접 수행했다는 점입니다.**

---

## 3. Tech Stack

### Backend

| 기술 | 사용 목적 |
|---|---|
| Java 17 | 백엔드 개발 언어 |
| Spring Boot 4.1.2 | REST API 서버 |
| Spring Data JPA | 데이터 접근 및 ORM |
| Spring Security | 인증 및 접근 제어 |
| Bean Validation | 요청 데이터 검증 |
| Gradle | 빌드 및 의존성 관리 |
| springdoc-openapi 3.0.0 | API 문서화 |

### Database

| 기술 | 사용 목적 |
|---|---|
| MySQL | 고객 및 대출 신청 데이터 저장 (런타임 / Compose 이미지 8.0.41) |
| H2 | 자동화 테스트 기본 DB (`test` 프로필) |
| Testcontainers (MySQL 8.0.41) | 동시성·상태 IT용 실 MySQL (JUnit tag `mysql`) |

### Infrastructure & Tools

| 기술 | 사용 목적 |
|---|---|
| Docker | 애플리케이션 컨테이너화 |
| Docker Compose | 로컬 실행 환경 구성 |
| AWS ECR | Docker 이미지 저장 |
| AWS ECS Fargate | 컨테이너 애플리케이션 실행 |
| AWS ALB | 외부 요청 분산 및 헬스 체크 |
| AWS RDS | 데이터베이스 운영 환경 |
| AWS CloudWatch | 애플리케이션 로그 확인 |
| Cursor AI Agent | 개발 작업 및 오류 분석 보조 |

---

## 4. System Architecture

### 전체 구조

```mermaid
flowchart TD
    A["Client"] --> B["AWS Application Load Balancer"]
    B --> C["AWS ECS Fargate"]
    C --> D["Spring Boot REST API"]
    D --> E["Spring Security"]
    D --> F["Service Layer"]
    F --> G["Spring Data JPA"]
    G --> H["AWS RDS MySQL"]
    C --> I["AWS CloudWatch"]
    J["Docker Image"] --> K["AWS ECR"]
    K --> C
```

### 요청 처리 흐름

1. 클라이언트가 ALB를 통해 API 요청을 전달합니다.
2. ECS Fargate에서 실행 중인 Spring Boot 애플리케이션이 요청을 처리합니다.
3. Spring Security에서 인증 및 접근 권한을 확인합니다.
4. Controller에서 요청을 전달받고 Service에서 비즈니스 로직을 수행합니다.
5. Repository를 통해 RDS에 데이터를 조회하거나 저장합니다.
6. 애플리케이션 로그는 CloudWatch에서 확인할 수 있도록 구성했습니다.

---

## 5. Core Features

### 5-1. 고객 관리

고객 정보를 등록하고 조회하는 기능을 구현했습니다.

- 고객 등록
- 고객 단건 조회
- 고객 목록 페이징 조회
- 주민등록번호 암호화 저장
- 개인정보 마스킹 응답

주민등록번호는 민감한 개인정보이므로 평문으로 저장하지 않도록 처리했습니다.

### 5-2. 대출 신청 관리

고객이 대출을 신청하고 신청 상태를 확인할 수 있도록 구현했습니다.

- 대출 신청 등록
- 대출 신청 단건 조회
- 고객별 대출 신청 목록 조회
- 대출 신청 취소
- 신청 상태에 따른 처리 제한

### 5-3. 대출 심사 관리

대출 신청 이후 심사 담당자가 심사를 시작하고 결과를 처리하는 흐름을 구현했습니다.

- 심사 시작
- 심사 결과 등록
- 승인 및 거절 처리
- 추가 서류 요청 처리
- 허용되지 않은 상태 변경 방지

### 대출 신청 상태 흐름

```mermaid
stateDiagram-v2
    [*] --> SUBMITTED
    SUBMITTED --> UNDER_REVIEW: 심사 시작
    SUBMITTED --> CANCELLED: 신청 취소
    UNDER_REVIEW --> APPROVED: 승인
    UNDER_REVIEW --> REJECTED: 거절
    UNDER_REVIEW --> SUPPLEMENT_REQUESTED: 추가 서류 요청
    SUPPLEMENT_REQUESTED --> UNDER_REVIEW: 심사 재개
```

각 상태에서 허용되는 작업을 제한하고, 유효하지 않은 상태 변경 요청은 예외로 처리하도록 구성했습니다.

---

## 6. Technical Challenges

이번 프로젝트에서 중점적으로 고려한 부분은 개인정보 보호, 중복 데이터 방지, 동시 요청에 따른 데이터 정합성입니다.

### 6-1. 주민등록번호 암호화 및 중복 확인

**문제**

주민등록번호는 민감한 개인정보이기 때문에 데이터베이스에 평문으로 저장할 수 없으며, 암호화된 값만으로는 동일한 고객의 중복 등록 여부를 확인하기 어렵습니다.

**해결**

- AES-256-GCM으로 주민등록번호 암호화
- HMAC-SHA256으로 중복 확인용 해시 생성
- 암호문과 HMAC 값을 분리하여 저장
- HMAC 컬럼에 UNIQUE 제약조건 적용
- API 응답에서는 주민등록번호 뒷자리를 마스킹

**처리 구조**

```mermaid
flowchart TD
    A["주민등록번호 입력"] --> B["AES-256-GCM 암호화"]
    A --> C["HMAC-SHA256 생성"]
    B --> D["암호문 저장"]
    C --> E["HMAC 저장 및 중복 확인"]
    E --> F["UNIQUE 제약조건"]
    D --> G["조회 시 복호화"]
    G --> H["응답 데이터 마스킹"]
```

**결과**

개인정보를 암호화하여 저장하면서도 HMAC 값을 활용해 동일한 주민등록번호의 중복 등록을 확인할 수 있도록 구성했습니다.

### 6-2. 중복 요청 및 동시성 제어

**문제**

대출 신청 취소나 심사 시작, 심사 결과 등록과 같은 요청이 동시에 들어오면 데이터 상태가 예상과 다르게 변경될 수 있습니다.

**해결**

- JPA 비관적 락(PESSIMISTIC_WRITE) 적용
- `findByIdForUpdate`를 통해 대상 데이터 조회 시 잠금 획득
- 상태 변경 로직에서 현재 상태와 요청 가능 여부 확인
- 트랜잭션 내에서 상태 변경 처리

특히 취소, 심사 시작, 심사 결과 등록 과정에서 동일한 대출 신청 데이터가 동시에 변경되지 않도록 데이터베이스 행 단위 잠금을 적용했습니다.

**결과**

동일한 대출 신청에 대한 동시 상태 변경을 제어하고, 허용되지 않은 상태 전이를 방지하도록 구성했습니다.

### 6-3. 예외 처리 및 입력값 검증

**문제**

잘못된 입력값이나 존재하지 않는 데이터에 대한 요청이 들어왔을 때 일관되지 않은 오류 응답이 발생할 수 있습니다.

**해결**

- Bean Validation을 활용한 요청 데이터 검증
- `@RestControllerAdvice` 기반 공통 예외 처리
- 비즈니스 예외와 데이터 무결성 예외 구분
- 공통 ErrorResponse 형식 적용
- 잘못된 상태 변경 요청에 대한 예외 처리

**결과**

API별로 흩어질 수 있는 오류 처리 로직을 공통화하고, 클라이언트가 일관된 오류 응답을 받을 수 있도록 구성했습니다.

---

## 7. API Documentation

Swagger UI를 통해 API 명세를 확인하고 요청을 실행할 수 있도록 구성했습니다.

### Customer API

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/customers` | 고객 등록 |
| GET | `/api/customers/{customerId}` | 고객 단건 조회 |
| GET | `/api/customers?page=&size=` | 고객 목록 조회 |

### Loan Application API

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/loan-applications` | 대출 신청 |
| GET | `/api/loan-applications/{applicationId}` | 대출 신청 단건 조회 |
| GET | `/api/customers/{customerId}/loan-applications` | 고객별 대출 신청 조회 |
| DELETE | `/api/loan-applications/{applicationId}` | 대출 신청 취소 |
| POST | `/api/loan-applications/{applicationId}/review` | 심사 시작 |
| POST | `/api/loan-applications/{applicationId}/result` | 심사 결과 등록 |

### 심사 결과 요청 예시

```json
{
  "result": "APPROVED"
}
```

심사 결과는 다음 값 중 하나를 사용합니다.

- `APPROVED`
- `REJECTED`
- `SUPPLEMENT_REQUESTED`

---

## 8. Test

기능 구현 이후 서비스 로직과 API 동작을 검증하기 위해 테스트 코드를 작성했습니다.

### 테스트 구성 (H2)

프로필 `test` → H2 in-memory. Compose/운영 MySQL 볼륨은 사용하지 않습니다.

| 테스트 클래스 | 검증 내용 |
|---|---|
| `LoanApplicationServiceTest` | 대출 신청 서비스 로직 |
| `RrnCryptoServiceTest` | 주민등록번호 암호화 및 복호화 |
| `CustomerControllerTest` | 고객 API |
| `LoanApplicationControllerTest` | 대출 신청 API |
| `SecurityConfigTest` | 보안 설정 |
| `CustomerApiIntegrationTest` | 고객 API 통합 동작 |
| `LoanApplicationApiIntegrationTest` | 대출 신청 API 통합 동작 |
| `LoanApplicationConcurrencyTest` | 대출 신청 동시성 |
| `CustomerConcurrencyTest` | 고객 중복 요청 및 동시성 |
| `LoanFlowApplicationTests` | 애플리케이션 테스트 |
| `BaseEntityAuditingTest` | 생성 및 수정 시간 관리 |

H2 스위트는 위 **11개** 테스트 클래스로 구성됩니다.

### MySQL 8.0.41 Testcontainers (동시성·상태 검증)

프로필 `mysql-it`, JUnit tag `mysql`. 이미지 `mysql:8.0.41`, 격리 수준 REPEATABLE-READ, `innodb_lock_wait_timeout=5`. Docker Desktop 필요. **AWS/운영 DB는 사용하지 않습니다.** Docker가 없으면 해당 클래스는 Skip됩니다.

| 테스트 클래스 | 검증 내용 |
|---|---|
| `MysqlEnvironmentIT` | MySQL 버전·격리 수준·lock wait |
| `LoanApplicationMysqlConcurrencyIT` | APPROVED∥REJECTED, cancel∥startReview, 중복 cancel |
| `CustomerMysqlConcurrencyIT` | 동일 주민번호 동시·순차 중복 |
| `LoanApplicationMysqlStatePolicyIT` | 불법 상태 전이 → 409 |
| `CustomerMysqlDuplicatePolicyIT` | 중복 주민번호 → 409 |

### 실행 명령

```powershell
# H2만 (MySQL Testcontainers IT 제외)
.\gradlew.bat test --rerun-tasks -PexcludeTags=mysql

# MySQL IT만
.\gradlew.bat test --rerun-tasks -PincludeTags=mysql
```

### 로컬 실측 결과 (Asia/Seoul Desktop, AWS 아님)

| 스위트 | 명령 | 결과 |
|---|---|---|
| H2 | `-PexcludeTags=mysql` | **68/68 PASS** |
| MySQL IT | `-PincludeTags=mysql` × **3회** (`--rerun-tasks`) | 매회 **12/12 PASS** |

동시성(JUnit XML `system-out`): `successes=1`, `conflicts=1`, **`lockFailures=0`** (3회 모두). 동일 주민번호 동시 등록 `rows=1`.  
상세 증빙(콘솔·JUnit XML·HTML): 프로젝트 스토어 `docs/loanflow-test-evidence.md` 및 `docs/test-evidence/` (레포 외부 보관).

---

## 9. Deployment

### 배포 환경

AWS 환경에 Spring Boot 애플리케이션을 Docker 이미지로 배포했습니다.

| 구성 요소 | 역할 |
|---|---|
| AWS ECR | Docker 이미지 저장 |
| AWS ECS Fargate | 애플리케이션 실행 |
| AWS ALB | 외부 요청 수신 및 전달 |
| AWS RDS | 데이터베이스 |
| AWS CloudWatch | 실행 로그 확인 |

### 배포 흐름

```mermaid
flowchart TD
    A["Spring Boot Application"] --> B["Gradle Build"]
    B --> C["Docker Image Build"]
    C --> D["Amazon ECR Push"]
    D --> E["ECS Task Definition"]
    E --> F["ECS Fargate"]
    F --> G["Application Load Balancer"]
    G --> H["External Access"]
```

### 배포 과정에서 해결한 문제

#### 1. ALB와 ECS 태스크의 가용 영역 불일치

**문제**

ECS 태스크는 실행 중이었지만 Target Group에서 정상적으로 연결되지 않고 `Unused` 상태가 발생했습니다.

**원인**

ECS 태스크가 실행된 가용 영역과 ALB에 활성화된 가용 영역이 일치하지 않았습니다.

**해결**

- ECS 태스크의 네트워크 정보를 확인했습니다.
- Target Group의 상태를 확인했습니다.
- ALB의 네트워크 매핑과 ECS 태스크의 가용 영역을 비교했습니다.
- ECS 태스크가 실행되는 가용 영역을 ALB 네트워크 매핑에 추가했습니다.

**결과**

Target Group 상태가 `Healthy`로 변경되어 ALB를 통한 요청 전달이 가능해졌습니다.

#### 2. Health Check 엔드포인트 부재

**문제**

ALB의 Health Check 경로로 `/health`를 설정했지만, 애플리케이션에 해당 경로가 구현되어 있지 않아 정상적인 상태 확인이 되지 않았습니다.

**해결**

Spring Boot에 HealthController를 추가하고 `/health` 요청에 상태값을 반환하도록 구현했습니다.

```java
@RestController
public class HealthController {

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }
}
```

이후 Gradle 빌드, Docker 이미지 재생성, ECR 업로드, ECS 재배포 과정을 진행했습니다.

**결과**

ALB를 통한 Health Check 요청에 HTTP 200 응답이 반환되고, 다음과 같은 결과를 확인했습니다.

```json
{
  "status": "UP"
}
```

### 배포 후 확인 사항

- ECS Fargate 태스크 실행 상태 확인
- Target Group `Healthy` 상태 확인
- CloudWatch에서 Spring Boot 시작 로그 확인
- RDS MySQL 연결 및 애플리케이션 시작 로그 확인
- ALB를 통한 `/health` 외부 접속 확인
- Swagger UI 외부 접속 확인

> 배포 환경에서는 `/health` 응답과 Swagger UI 접속까지 확인했습니다. 개별 고객 및 대출 업무 API의 실제 요청·응답 검증은 별도 진행하지 않았으므로, 배포 후 모든 비즈니스 API가 검증되었다고 표현하지 않습니다.

### Deployed Service

- Health Check: http://loanflow-alb-1306849824.ap-northeast-2.elb.amazonaws.com/health
- Swagger UI: http://loanflow-alb-1306849824.ap-northeast-2.elb.amazonaws.com/swagger-ui/index.html

---

## 10. Project Structure

```text
src
├── main
│   ├── java
│   │   └── com.loanflow
│   │       ├── customer
│   │       │   ├── controller
│   │       │   ├── service
│   │       │   ├── repository
│   │       │   ├── entity
│   │       │   └── dto
│   │       ├── loan
│   │       │   ├── controller
│   │       │   ├── service
│   │       │   ├── repository
│   │       │   ├── entity
│   │       │   └── dto
│   │       ├── security
│   │       ├── common
│   │       │   ├── exception
│   │       │   └── response
│   │       └── health
│   └── resources
│       └── application.yml
└── test
    └── java
        └── com.loanflow
```

---

## 11. Run Locally

### Requirements

- Java 17
- Docker
- Docker Compose

### Environment Variables

실행에 필요한 설정값은 환경변수로 분리했습니다.

| 변수 | 설명 |
|---|---|
| `DB_HOST` | 데이터베이스 호스트 |
| `DB_PORT` | 데이터베이스 포트 |
| `DB_USERNAME` | 데이터베이스 계정 |
| `DB_PASSWORD` | 데이터베이스 비밀번호 |
| `RRN_ENCRYPTION_KEY` | 주민등록번호 암호화 키 |
| `RRN_HMAC_SECRET` | HMAC 생성용 비밀키 |
| `SECURITY_PASSWORD` | 관리자 인증 비밀번호 |
| `SPRING_PROFILES_ACTIVE` | 실행 프로파일 |

실제 비밀번호, 암호화 키 등 민감한 값은 저장소에 커밋하지 않고 환경변수로 관리합니다.

### Gradle 실행

```bash
./gradlew bootRun
```

Windows 환경에서는 다음 명령어를 사용합니다.

```powershell
.\gradlew.bat bootRun
```

### Docker Compose 실행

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

---

## 12. Retrospective

이번 프로젝트를 진행하면서 API 기능 구현뿐 아니라 실제 서비스가 실행되기까지 필요한 여러 요소를 함께 경험했습니다.

특히 다음 세 가지를 중점적으로 다뤘습니다.

**첫째, 금융 데이터의 보호와 정합성입니다.**

주민등록번호 암호화와 중복 확인, 대출 신청 상태 관리, 비관적 락을 적용하면서 데이터가 잘못 저장되거나 동시에 변경되는 상황을 고려했습니다.

**둘째, 테스트를 통한 검증입니다.**

서비스 로직뿐 아니라 API 통합 테스트와 동시성 테스트를 구성하면서 기능이 정상적으로 동작하는 경우뿐 아니라 중복 요청과 잘못된 상태 변경도 확인할 수 있도록 했습니다.

**셋째, Cursor AI Agent를 활용한 개발 과정입니다.**

익숙하지 않은 구현이나 배포 오류를 만났을 때 작업을 작은 단위로 나누고, Cursor AI Agent를 활용해 구현 방향과 오류 원인을 파악했습니다. 다만 AI가 제안한 결과를 그대로 적용하기보다 프로젝트 구조와 요구사항에 맞는지 확인하고 실제 실행 결과로 검증하는 과정이 중요하다는 점을 경험했습니다.

이번 프로젝트는 요구사항 정리부터 API 구현, 테스트, Docker 구성, AWS 배포
