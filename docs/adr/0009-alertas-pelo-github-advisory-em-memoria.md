# Abas de alertas pelo GitHub Advisory Database, em memória

As abas Comprometidos e Vulnerabilidades vêm da API de alertas do GitHub (`/advisories?type=malware` e `type=reviewed`, por ecossistema, do mais novo para o mais antigo). Uma atualização agendada busca as duas abas de npm, Maven e PyPI ao subir e a cada 15 minutos, e guarda o resultado pronto na memória. A requisição do usuário só lê essa cópia: não chama serviço externo nem o banco, então o custo é o mesmo com uma pessoa olhando ou com mil. Se a atualização falha, a cópia anterior continua no ar e, depois de duas atualizações perdidas, sai marcada como incompleta, com a idade.

Para separar versão sequestrada de pacote criado para atacar, o Prumo olha o registro do pacote. Quando o alerta afeta todas as versões (`>= 0`), o pacote nasceu malicioso e não há o que consultar. Quando afeta só algumas, o pacote que já existia 90 dias antes do alerta e tinha mais de 3 versões é tratado como sequestrado. No Maven, que não publica datas, vale só a contagem. Em 23/12/2026, dos 200 alertas de malware mais recentes de npm e PyPI, a regra marcou 3, entre eles o `pymilvus` (7 anos, 154 versões).

## Opções consideradas

- OSV (`modified_id.csv` por ecossistema e `/v1/vulns/{id}`): o Prumo já usa o OSV, mas o arquivo ordena por modificação, não por publicação, e cada registro pede uma chamada de detalhe. Só o npm recebe centenas de registros de malware por dia.
- Buscar nas fontes a cada requisição, com cache: o primeiro visitante depois de o cache expirar espera dezenas de chamadas, e vários ao mesmo tempo multiplicam as chamadas ao GitHub, que aceita 60 por hora por IP sem token.
- Guardar a cópia no Postgres: sobreviveria a um reinício, mas a cópia tem cerca de 1 MB e a primeira atualização leva segundos. Não compensa uma tabela e uma migração.
- Usar só a faixa de versões para classificar: no PyPI todo alerta de malware traz versão específica, inclusive os de pacotes que nunca foram legítimos.

## Consequências

- A memória fica limitada: a cópia das seis abas tem cerca de 1 MB, o histórico do pacote é lido em streaming (o documento de um pacote grande do npm passa de vários MB) e no máximo 4 consultas de histórico rodam ao mesmo tempo.
- `GITHUB_TOKEN` é opcional. Sem ele, as 6 chamadas a cada 15 minutos cabem no limite de 60 por hora, mas o limite é por IP e a hospedagem pode dividir o IP de saída com outros serviços.
- Logo depois de a API subir, as abas respondem 503 com `Retry-After` por alguns segundos, até a primeira atualização terminar.
- A classificação é uma estimativa a partir do registro. Um pacote sequestrado pouco depois de criado aparece como criado para atacar.
