# 🙏 참아보살 Backend

> 오늘의 유혹, 같이 참아봐요. <br/>
> 참아보살은 친구와 함께 소비를 참는 절약 챌린지입니다. 토스 앱 안에서 바로 여는 앱인토스 미니앱입니다.

- 서비스 바로가기 (앱인토스): https://tossminiapp.com/s/hpakedl9
- 프론트엔드 레포: [34th_Meetup_Team5_CHAMABOSAL_Front](https://github.com/kusitms-com/34th_Meetup_Team5_CHAMABOSAL_Front)

## ✨ 서비스 소개

참고 싶은 소비(배달, 간식, 쇼핑 등)로 방을 만들고 친구를 초대해, 매일 인증하고 서로 투표하며 함께 참는 서비스입니다.

| 기능 | 설명 |
|---|---|
| 방 만들기 & 초대 | 참을 소비를 정해 방을 만들고 초대 링크로 친구를 부릅니다 |
| 번뇌 인증 | 매일 "참았어요" 또는 "못 참았어요"로 인증합니다 |
| 투표 & 이마 톡톡 | "오늘 가장 크게 흔들린 보살"을 투표로 뽑고, 뽑힌 친구의 이마를 톡톡 두드립니다 |
| 공양미 한 솥 | 멤버들의 활동으로 방의 솥이 차고, 목표를 채우면 전원이 보너스 공양미를 받습니다 |
| 곳간 | 공양미로 아이템을 사서 내 보살을 꾸미고, 빠진 나발을 심거나 이마 방어권을 삽니다 |

## 🛠 기술 스택

| 분류 | 기술 |
|---|---|
| Language / Framework | Java 21, Spring Boot 4, Spring Data JPA, Spring Security |
| Database | 운영: MySQL 8.4 · 테스트: H2 |
| 인증 | 앱인토스(토스) 로그인, JWT |
| Storage | AWS S3 |
| Test | JUnit 5, ArchUnit, k6 |
| Infra | Gabia, k3s, Traefik, cert-manager, Tailscale, Ansible |
| CI/CD | GitHub Actions, GHCR |
| Monitoring | Grafana Cloud, Discord |

## 🏗 아키텍처

<p align="center">
  <img src="docs/images/readme/architecture.png" alt="참아보살 인프라 아키텍처" />
</p>

- **CI/CD**: PR마다 테스트를 돌리고, `dev`에 머지되면 이미지 빌드(GHCR) → Tailscale로 접속해 k3s에 배포합니다.
- **서버**: 서버 한 대의 k3s에서 앱·MySQL·Gateway·백업을 매니페스트(`k8s/`)로 관리하고, 서버 설정은 Ansible(`infra/`)로 합니다.
- **운영**: 관리 접속은 Tailscale로만 열고, MySQL은 매일 S3로 백업합니다.
- **모니터링**: Grafana Cloud로 지표·로그를 모으고, 장애 알림과 5xx 에러는 Discord로 받습니다.

## 🗂 ERD

<p align="center">
  <img src="docs/images/readme/erd.png" alt="참아보살 ERD" />
</p>

## 📐 개발 방식

- **명세 기반 개발**: 기능 규칙을 명세(`docs/spec/`)로 먼저 정리하고, 명세의 시나리오마다 테스트를 하나씩 만든 뒤 구현합니다.
- **규칙 자동 검사**: ArchUnit과 에러 코드 스냅샷 테스트로 팀 코드 규칙을 CI에서 검사합니다.
- **부하테스트**: k6로 인증·투표 마감 직전 몰림 등을 측정하고 결과로 병목을 개선했습니다. ([`loadtest/results`](loadtest/results))
- **협업**: 이슈 → PR → CodeRabbit 리뷰 → 머지 흐름으로 작업하고, Claude Code에 프로젝트 규칙을 두고 함께 개발했습니다.
