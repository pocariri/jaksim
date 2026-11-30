# 배포 절차: AWS EC2

작심내기를 AWS에 올리는 순서와, 발표 뒤에 지우는 순서다.
과제 조건(한성대 2026-2 클라우드 컴퓨팅)은 **직접 만든 VPC `80.80.0.0/16`(8반) 안의 EC2에 배포**하는 것이다.

> 이 문서의 명령은 계획 단계의 약속이다. 실제로 실행하면서 달라진 곳은 이 문서를 고친다.
> 2026-11-30에 이 순서대로 배포했다. 네트워크와 서버(1, 2번)는 사장님이 AWS 콘솔에서 같은 값으로 직접 만들었고,
> 서버 준비와 앱 올리기(3, 4번)는 아래 명령으로 실행했다. 1, 2번의 CLI 명령은 같은 일을 명령으로 할 때의 참고용이며 실행해 보지 않았다.
>
> **지금 떠 있는 주소: `http://52.79.68.135`** (인스턴스 `t4g.small`, 키 페어 `jaksim-key`)

## 구성

```text
인터넷
  │  80번(웹): 누구나 / 22번(SSH): 내 IP만
  ▼
[인터넷 게이트웨이 jaksim-igw]
  │
[VPC jaksim-vpc 80.80.0.0/16]
  └─[공개 서브넷 jaksim-public-a 80.80.1.0/24, ap-northeast-2a]
       └─[EC2 jaksim-server + 고정 IP(Elastic IP)]
            └─ Docker Compose
                 ├─ nginx    :80   React 화면 + /api 프록시 (/api/admin은 404)
                 ├─ backend  :8080 Spring Boot (서버 안에서만 열림)
                 └─ mysql    :3306 MySQL 8.4 (서버 안에서만 열림)
```

- 리전(지역): 서울 `ap-northeast-2`
- 서버 한 대에 세 컨테이너를 모두 올린다. 사진과 DB는 Docker 볼륨(서버 디스크)에 둔다.
- 접속 주소는 `http://<고정 IP>`다. 도메인과 HTTPS는 쓰지 않는다(알고 받아들인 약점).

| 자원 | 이름 | 값 |
|---|---|---|
| VPC | `jaksim-vpc` | `80.80.0.0/16` |
| 서브넷 | `jaksim-public-a` | `80.80.1.0/24`, `ap-northeast-2a`, 공개 IP 자동 배정 |
| 인터넷 게이트웨이 | `jaksim-igw` | VPC에 연결 |
| 라우팅 표 | `jaksim-public-rt` | `0.0.0.0/0` → 인터넷 게이트웨이, 서브넷에 연결 |
| 보안 그룹 | `jaksim-web-sg` | 들어오는 것: 80번은 `0.0.0.0/0`, 22번은 내 IP `/32` |
| 키 페어 | `jaksim-key` | 개인 키는 `~/.ssh/jaksim-key.pem` (저장소 밖) |
| EC2 | `jaksim-server` | Amazon Linux 2023, 디스크 gp3 20GB. 종류는 아래 "만들기 전에 정할 것" |
| 고정 IP | `jaksim-eip` | EC2에 연결 |

## 만들기 전에 정할 것

요금이 나오는 자원(EC2, 고정 IP, 디스크)은 **사장님께 예상 비용을 알리고 확인받은 뒤에** 만든다.

1. **계정의 무료 조건을 확인한다.** AWS 무료 사용 조건은 계정을 만든 시기에 따라 다르다.
   AWS 콘솔의 Billing(결제) → Free Tier(프리 티어) 또는 Credits(크레딧)에서 본다.
2. **인스턴스 종류를 고른다.**

   | 후보 | CPU | 메모리 | 고르는 경우 |
   |---|---|---|---|
   | `t4g.small` | ARM | 2GB | 권장. 개발 컴퓨터(Apple Silicon)와 CPU 종류가 같아 이미지를 그대로 쓸 수 있고, 메모리가 넉넉하다 |
   | `t3.small` | x86 | 2GB | ARM을 쓸 수 없을 때. 이미지를 x86용으로 다시 빌드해야 한다(느리다) |
   | `t3.micro` | x86 | 1GB | 무료 조건이 이 종류에만 해당하고 요금을 0원으로 맞추려 할 때. 스왑 2GB가 꼭 필요하다 |

3. **예상 비용** (서울 리전, 팀장이 기억하는 대략의 값이다. 만들기 직전에 AWS 요금 페이지에서 다시 확인한다.)

   | 항목 | 시간당 | 하루 |
   |---|---|---|
   | EC2 `t4g.small` / `t3.small` | 약 $0.02 ~ $0.03 | 약 $0.5 ~ $0.7 |
   | 공개 IPv4 주소 1개 | $0.005 | $0.12 |
   | 디스크 gp3 20GB | - | 약 $0.06 |
   | **합계** | | **하루 약 $0.7 ~ $0.9 (1,000원 안팎)** |

   무료 조건이나 크레딧이 있으면 그만큼 줄어든다. 발표 뒤 바로 지우면 사흘 치 정도다.

4. **이 계정에서 확인한 것 (2026-11-30, AWS CLI로 조회)**
   - 무료 플랜(Free plan)이 켜져 있고 크레딧이 약 $119 남아 있다. 플랜은 2027-03-08에 끝난다.
     위 비용은 크레딧에서 빠지므로 실제로 내는 돈은 없을 것으로 본다.
   - 무료 대상 인스턴스 종류에 `t4g.small`(ARM, 2GB)이 들어 있다. `t3.small`, `t3.micro`, `t4g.micro`도 대상이다.
   - 서울 리전에는 기본 VPC(`172.31.0.0/16`)만 있고, 서버와 고정 IP는 없다.

## 1. 네트워크 만들기 (요금 없음)

개발 컴퓨터에서 실행한다. AWS CLI가 서울 리전으로 설정돼 있다(`aws configure list`).
만든 자원의 ID를 변수에 담아 다음 명령에서 쓴다. 터미널을 새로 열면 변수가 사라지므로 한 번에 이어서 실행한다.

```bash
export AWS_DEFAULT_REGION=ap-northeast-2
aws sts get-caller-identity          # 어느 계정인지 먼저 확인한다

# VPC
VPC_ID=$(aws ec2 create-vpc --cidr-block 80.80.0.0/16 \
  --tag-specifications 'ResourceType=vpc,Tags=[{Key=Name,Value=jaksim-vpc}]' \
  --query Vpc.VpcId --output text)

# 공개 서브넷 (만들어지는 서버에 공개 IP를 자동으로 붙인다)
SUBNET_ID=$(aws ec2 create-subnet --vpc-id $VPC_ID --cidr-block 80.80.1.0/24 \
  --availability-zone ap-northeast-2a \
  --tag-specifications 'ResourceType=subnet,Tags=[{Key=Name,Value=jaksim-public-a}]' \
  --query Subnet.SubnetId --output text)
aws ec2 modify-subnet-attribute --subnet-id $SUBNET_ID --map-public-ip-on-launch

# 인터넷 게이트웨이 (VPC와 인터넷을 잇는 문)
IGW_ID=$(aws ec2 create-internet-gateway \
  --tag-specifications 'ResourceType=internet-gateway,Tags=[{Key=Name,Value=jaksim-igw}]' \
  --query InternetGateway.InternetGatewayId --output text)
aws ec2 attach-internet-gateway --internet-gateway-id $IGW_ID --vpc-id $VPC_ID

# 라우팅 표 (바깥으로 나가는 길을 인터넷 게이트웨이로 잡는다)
RT_ID=$(aws ec2 create-route-table --vpc-id $VPC_ID \
  --tag-specifications 'ResourceType=route-table,Tags=[{Key=Name,Value=jaksim-public-rt}]' \
  --query RouteTable.RouteTableId --output text)
aws ec2 create-route --route-table-id $RT_ID --destination-cidr-block 0.0.0.0/0 --gateway-id $IGW_ID
aws ec2 associate-route-table --route-table-id $RT_ID --subnet-id $SUBNET_ID

# 보안 그룹 (방화벽): 웹은 누구나, SSH는 내 IP만
MY_IP=$(curl -s https://checkip.amazonaws.com)
SG_ID=$(aws ec2 create-security-group --group-name jaksim-web-sg \
  --description "jaksim web 80 from anywhere, ssh 22 from my ip" --vpc-id $VPC_ID \
  --tag-specifications 'ResourceType=security-group,Tags=[{Key=Name,Value=jaksim-web-sg}]' \
  --query GroupId --output text)
aws ec2 authorize-security-group-ingress --group-id $SG_ID --protocol tcp --port 80 --cidr 0.0.0.0/0
aws ec2 authorize-security-group-ingress --group-id $SG_ID --protocol tcp --port 22 --cidr $MY_IP/32

echo "VPC=$VPC_ID SUBNET=$SUBNET_ID IGW=$IGW_ID RT=$RT_ID SG=$SG_ID"
```

## 2. 서버 만들기 (여기부터 요금이 나온다)

```bash
# 키 페어: 개인 키는 저장소 밖에 두고 나만 읽게 한다
aws ec2 create-key-pair --key-name jaksim-key --key-type ed25519 \
  --query KeyMaterial --output text > ~/.ssh/jaksim-key.pem
chmod 400 ~/.ssh/jaksim-key.pem

# 인스턴스 종류와 CPU 종류 ("만들기 전에 정할 것"에서 고른 값)
INSTANCE_TYPE=t4g.small
ARCH=arm64            # t3 계열이면 x86_64

# Amazon Linux 2023의 최신 이미지 ID
AMI_ID=$(aws ssm get-parameter \
  --name /aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-$ARCH \
  --query Parameter.Value --output text)

INSTANCE_ID=$(aws ec2 run-instances --image-id $AMI_ID --instance-type $INSTANCE_TYPE \
  --key-name jaksim-key --subnet-id $SUBNET_ID --security-group-ids $SG_ID \
  --block-device-mappings 'DeviceName=/dev/xvda,Ebs={VolumeSize=20,VolumeType=gp3,DeleteOnTermination=true}' \
  --tag-specifications 'ResourceType=instance,Tags=[{Key=Name,Value=jaksim-server}]' \
  --query 'Instances[0].InstanceId' --output text)
aws ec2 wait instance-running --instance-ids $INSTANCE_ID

# 고정 IP: 서버를 껐다 켜도 주소가 바뀌지 않는다
ALLOC_ID=$(aws ec2 allocate-address --domain vpc \
  --tag-specifications 'ResourceType=elastic-ip,Tags=[{Key=Name,Value=jaksim-eip}]' \
  --query AllocationId --output text)
aws ec2 associate-address --instance-id $INSTANCE_ID --allocation-id $ALLOC_ID
SERVER_IP=$(aws ec2 describe-addresses --allocation-ids $ALLOC_ID --query 'Addresses[0].PublicIp' --output text)
echo "INSTANCE=$INSTANCE_ID IP=$SERVER_IP"

ssh -i ~/.ssh/jaksim-key.pem ec2-user@$SERVER_IP      # 접속 확인
```

## 3. 서버 준비

서버에 SSH로 접속해서 실행한다.

```bash
# Docker
sudo dnf install -y docker
sudo systemctl enable --now docker
sudo usermod -aG docker ec2-user        # 다시 접속해야 적용된다

# Docker Compose (Amazon Linux 2023의 기본 저장소에는 없어서 직접 받는다)
sudo mkdir -p /usr/local/lib/docker/cli-plugins
sudo curl -sSL "https://github.com/docker/compose/releases/latest/download/docker-compose-linux-$(uname -m)" \
  -o /usr/local/lib/docker/cli-plugins/docker-compose
sudo chmod +x /usr/local/lib/docker/cli-plugins/docker-compose
docker compose version

# 스왑 2GB (디스크를 메모리처럼 쓰는 설정. 메모리가 1GB급이면 꼭, 2GB여도 안전하게 잡는다)
sudo dd if=/dev/zero of=/swapfile bs=1M count=2048
sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile swap swap defaults 0 0' | sudo tee -a /etc/fstab

# 시간대 (자정 정산은 컨테이너의 TZ=Asia/Seoul을 따르지만, 서버 기록도 한국 시간으로 본다)
sudo timedatectl set-timezone Asia/Seoul
```

## 4. 앱 올리기

서버에서 빌드하지 않는다(메모리가 작아 실패하기 쉽다). 개발 컴퓨터에서 서버의 CPU 종류에 맞게 빌드해 옮긴다.

```bash
# 개발 컴퓨터에서
PLATFORM=linux/arm64            # t3 계열이면 linux/amd64
DOCKER_DEFAULT_PLATFORM=$PLATFORM docker compose -f deploy/docker-compose.yml build
docker pull --platform $PLATFORM mysql:8.4
docker save jaksim-backend jaksim-nginx mysql:8.4 | gzip -1 > /tmp/jaksim-images.tar.gz   # 약 400MB

ssh -i ~/.ssh/jaksim-key.pem ec2-user@$SERVER_IP 'mkdir -p ~/jaksim/deploy'
scp -i ~/.ssh/jaksim-key.pem /tmp/jaksim-images.tar.gz ec2-user@$SERVER_IP:~/jaksim/
scp -i ~/.ssh/jaksim-key.pem deploy/docker-compose.yml deploy/docker-compose.prod.yml ec2-user@$SERVER_IP:~/jaksim/deploy/
```

```bash
# 서버에서
cd ~/jaksim
gunzip -c jaksim-images.tar.gz | docker load && rm jaksim-images.tar.gz

# deploy/.env는 서버에서 직접 만든다. 로컬과 다른 새 값을 넣는다.
# 필요한 이름: MYSQL_ROOT_PASSWORD, MYSQL_PASSWORD, ADMIN_KEY, DEMO_PASSWORD (deploy/.env.example 참고)
vi deploy/.env && chmod 600 deploy/.env

docker compose -f deploy/docker-compose.yml -f deploy/docker-compose.prod.yml up -d --no-build
docker compose -f deploy/docker-compose.yml -f deploy/docker-compose.prod.yml ps
```

- `deploy/docker-compose.prod.yml`은 서버에서만 덧붙이는 설정이다. Java 힙을 최대 512MB로, MySQL 버퍼를 256MB로 제한한다.
- `--no-build`로 띄우면 서버에 소스 폴더가 없어도 옮겨 온 이미지로 뜬다.
- 띄운 직후 메모리 사용: backend 약 355MB, mysql 약 230MB, nginx 약 8MB (서버 메모리 1.8GB, 스왑 2GB).

**코드를 고친 뒤 다시 올릴 때**는 4번을 처음부터 다시 한다(mysql 이미지는 빼도 된다).
DB와 사진은 볼륨에 남으므로 지워지지 않는다. 다만 서버가 재시작되면 모두 로그아웃된다.

## 5. 배포 뒤 확인

- `http://<고정 IP>`에서 `specs/001-habit-bet/quickstart.md`의 1, 4, 6, 11번과 발표 시연 흐름을 실제 폰으로 확인한다.
  아이폰의 HEIC 사진이 줄여져 올라가는지도 본다.
- `http://<고정 IP>/api/swagger-ui`가 열리는지 본다.
- `http://<고정 IP>/api/admin/demo-seed`가 404인지 본다.
- 시연 데이터는 서버 안에서 만든다.

  ```bash
  cd ~/jaksim && set -a && . deploy/.env && set +a
  curl -X POST http://localhost:8080/api/admin/demo-seed -H "X-Admin-Key: $ADMIN_KEY"
  ```

## 발표 날 주의

- **SSH는 보안 그룹에 등록한 IP에서만 된다.** 강의실에서는 IP가 달라 접속되지 않는다.
  시연 데이터는 집에서 미리 만들어 두거나, 강의실에서 아래 명령으로 그 자리의 IP를 추가한다.

  ```bash
  aws ec2 authorize-security-group-ingress --group-id $SG_ID --protocol tcp --port 22 \
    --cidr $(curl -s https://checkip.amazonaws.com)/32
  ```

- 웹(80번)은 어디서나 열린다. 폰은 강의실 와이파이든 통신사 망이든 상관없다.
- 시연 데이터를 다시 만들면 시연 그룹 번호가 바뀐다. "시연 데이터 만들기 → 현황판 새로 열기" 순서로 한다.

## 발표 뒤 지우기

의존하는 것부터 거꾸로 지운다. 고정 IP는 서버에서 떼어 둔 채로도 요금이 나오므로 꼭 반납한다.

```bash
export AWS_DEFAULT_REGION=ap-northeast-2

aws ec2 terminate-instances --instance-ids $INSTANCE_ID
aws ec2 wait instance-terminated --instance-ids $INSTANCE_ID
aws ec2 release-address --allocation-id $ALLOC_ID

aws ec2 delete-security-group --group-id $SG_ID
aws ec2 detach-internet-gateway --internet-gateway-id $IGW_ID --vpc-id $VPC_ID
aws ec2 delete-internet-gateway --internet-gateway-id $IGW_ID
aws ec2 delete-subnet --subnet-id $SUBNET_ID
aws ec2 delete-route-table --route-table-id $RT_ID
aws ec2 delete-vpc --vpc-id $VPC_ID
aws ec2 delete-key-pair --key-name jaksim-key && rm -f ~/.ssh/jaksim-key.pem
```

ID를 담은 변수가 사라졌으면 이름표로 다시 찾는다.

```bash
aws ec2 describe-instances --filters Name=tag:Name,Values=jaksim-server \
  --query 'Reservations[].Instances[].[InstanceId,State.Name]' --output text
aws ec2 describe-addresses --filters Name=tag:Name,Values=jaksim-eip --query 'Addresses[].AllocationId' --output text
aws ec2 describe-vpcs --filters Name=tag:Name,Values=jaksim-vpc --query 'Vpcs[].VpcId' --output text
```

**지운 뒤 확인** (하나라도 남으면 요금이 계속 나온다)

```bash
aws ec2 describe-instances --filters Name=instance-state-name,Values=pending,running,stopping,stopped \
  --query 'Reservations[].Instances[].InstanceId' --output text     # 비어 있어야 한다
aws ec2 describe-addresses --query 'Addresses[].PublicIp' --output text   # 비어 있어야 한다
aws ec2 describe-volumes --query 'Volumes[].VolumeId' --output text       # 비어 있어야 한다
```

며칠 뒤 AWS 콘솔의 Billing(결제)에서 요금이 더 붙지 않는지 한 번 더 본다.
