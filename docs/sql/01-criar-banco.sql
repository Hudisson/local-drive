-- Local Drive: criação do banco e do usuário no MySQL já existente.
-- Execute como administrador do MySQL, por exemplo:
--   mysql -h 127.0.0.1 -P 3306 -u root -p < docs/sql/01-criar-banco.sql
--
-- O usuário é criado para 'localhost' e para '%', porque a API roda na
-- máquina e acessa o MySQL pela porta publicada do container; nesse caso,
-- a conexão pode chegar ao MySQL vinda da rede do Docker, e não de
-- 'localhost'. Os privilégios valem somente para o banco local_drive.

CREATE DATABASE IF NOT EXISTS local_drive
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'local_drive'@'localhost'
    IDENTIFIED BY 'local_drive_dev_password';

CREATE USER IF NOT EXISTS 'local_drive'@'%'
    IDENTIFIED BY 'local_drive_dev_password';

GRANT ALL PRIVILEGES ON local_drive.* TO 'local_drive'@'localhost';
GRANT ALL PRIVILEGES ON local_drive.* TO 'local_drive'@'%';

FLUSH PRIVILEGES;
