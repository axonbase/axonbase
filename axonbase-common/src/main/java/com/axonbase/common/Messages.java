package com.axonbase.common;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Internationalization (i18n) message bundle for AxonBase.
 * Supports pt-BR (default) and en. Configured via {@code lang} in axonbase.conf.
 */
public final class Messages {

    private static final Map<String, Map<String, String>> BUNDLES = new ConcurrentHashMap<>();

    private static final Map<String, String> PT_BR = Map.<String, String>ofEntries(
        Map.<String, String>entry("cert_login_title", "Login por Certificado Digital"),
        Map.<String, String>entry("cert_login_heading", "Login por Certificado Digital"),
        Map.<String, String>entry("cert_login_eyebrow", "AxonBase Secure Access"),
        Map.<String, String>entry("cert_login_subtitle", "Certificado validado. Use esta credencial temporária para iniciar uma sessão segura."),
        Map.<String, String>entry("cert_credential_ready", "Credencial pronta"),
        Map.<String, String>entry("cert_credential_unavailable", "Credencial indisponível"),
        Map.<String, String>entry("cert_verified", "Verificado"),
        Map.<String, String>entry("cert_expires_template", "Expira em __SECONDS__ segundos"),
        Map.<String, String>entry("cert_connection", "Conexão JDBC"),
        Map.<String, String>entry("cert_copy_user", "Copiar Usuário"),
        Map.<String, String>entry("cert_copy_password", "Copiar Senha"),
        Map.<String, String>entry("cert_copied", "Copiado!"),
        Map.<String, String>entry("cert_user_label", "Usuário (CPF/CNPJ)"),
        Map.<String, String>entry("cert_password_label", "Senha Temporária"),
        Map.<String, String>entry("cert_expires", "Expira em %d segundos"),
        Map.<String, String>entry("cert_instructions", "Instruções para DataGrip / JDBC"),
        Map.<String, String>entry("cert_url_label", "URL"),
        Map.<String, String>entry("cert_user_field", "Usuário"),
        Map.<String, String>entry("cert_password_field", "Senha"),
        Map.<String, String>entry("cert_ns_db", "Namespace e Database: escolha o escopo onde o usuário está registrado."),
        Map.<String, String>entry("cert_no_chain", "Este endpoint requer um certificado digital via TLS mútuo (mTLS).<br><br>Configure o servidor com <code>AXON_TLS_CERT</code>, <code>AXON_TLS_KEY</code> e <code>AXON_TLS_CA</code> apontando para o truststore JKS.<br><br>Alternativamente, use o cliente RPC com:<br><code>certificate.begin</code> e <code>certificate.complete</code>"),
        Map.<String, String>entry("cert_no_user", "Certificado validado, mas não foi possível extrair CPF/CNPJ automaticamente."),
        Map.<String, String>entry("cert_invalid_cpf", "CPF/CNPJ inválido: %s"),
        Map.<String, String>entry("cert_confirm", "Confirmar"),
        Map.<String, String>entry("cert_type_cpf", "Digite o CPF ou CNPJ:"),
        Map.<String, String>entry("cert_error", "Erro: %s"),
        Map.<String, String>entry("cert_store_not_found", "Truststore JKS <strong>%s</strong> não encontrado. Registre-o via POST /admin/truststores."),
        Map.<String, String>entry("auth_invalid", "credenciais inválidas"),
        Map.<String, String>entry("auth_required", "usuário não autenticado"),
        Map.<String, String>entry("auth_forbidden", "administração exige autenticação ROOT"),
        Map.<String, String>entry("auth_role_required", "operação exige o papel %s"),
        Map.<String, String>entry("session_read_only", "sessão somente leitura: escrita recusada"),
        Map.<String, String>entry("admin_restore_line_too_long", "linha do backup maior que %s bytes"),
        Map.<String, String>entry("admin_restore_body_too_large", "corpo do backup excede o limite aceito"),
        Map.<String, String>entry("http_role_cap_invalid", "Axon-Role-Cap inválido: %s (use viewer ou operator)"),
        Map.<String, String>entry("admin_invalid_backup_type", "tipo de backup inválido: use auto ou full"),
        Map.<String, String>entry("admin_backup_unconfigured", "backup S3 não está configurado"),
        Map.<String, String>entry("admin_backup_running", "já existe um backup em andamento"),
        Map.<String, String>entry("admin_restore_confirm", "confirme a restauração com confirm=true"),
        Map.<String, String>entry("admin_restore_cluster", "restauração por esta API não é suportada em cluster"),
        Map.<String, String>entry("admin_restore_not_empty", "o armazenamento tem dados; use force=true para sobrescrever"),
        Map.<String, String>entry("admin_restore_failed", "a restauração falhou"),
        Map.<String, String>entry("admin_internal_error", "erro interno"),
        Map.<String, String>entry("admin_invalid_name", "nome inválido: use letras, números e sublinhado, começando por letra"),
        Map.<String, String>entry("admin_invalid_scope", "escopo inválido: use ROOT, NAMESPACE ou DATABASE"),
        Map.<String, String>entry("admin_invalid_role", "papel inválido"),
        Map.<String, String>entry("admin_scope_params_required", "informe ns e db conforme o escopo"),
        Map.<String, String>entry("admin_invalid_expiry", "expiresInDays deve estar entre 1 e 3650"),
        Map.<String, String>entry("admin_invalid_status", "status inválido"),
        Map.<String, String>entry("admin_invalid_decision", "decisão inválida: use AUTHORIZED ou DENIED"),
        Map.<String, String>entry("admin_invalid_from", "parâmetro from inválido: use RFC 3339 ou epoch em milissegundos"),
        Map.<String, String>entry("admin_multipart_required", "envie multipart/form-data com name, password e file"),
        Map.<String, String>entry("admin_invalid_days", "days deve ser um inteiro"),
        Map.<String, String>entry("admin_invalid_field", "campo inválido: %s"),
        Map.<String, String>entry("admin_param_required", "parâmetro obrigatório: %s"),
        Map.<String, String>entry("admin_invalid_limit", "limit deve ser um inteiro positivo"),
        Map.<String, String>entry("admin_invalid_since", "since deve ser um instante RFC 3339"),
        Map.<String, String>entry("backup_stream_truncated", "backup criptografado truncado ou vazio"),
        Map.<String, String>entry("admin_invalid_export_type", "tipo de exportação inválido: use full ou incremental"),
        Map.<String, String>entry("admin_invalid_since_version", "since deve ser a versão (inteiro positivo) devolvida em X-Axon-Backup-Version"),
        Map.<String, String>entry("admin_backup_stream_invalid", "o corpo não é um backup .axbak válido: %s"),
        Map.<String, String>entry("admin_field_required", "campo obrigatório: %s"),
        Map.<String, String>entry("admin_not_found", "recurso não encontrado"),
        Map.<String, String>entry("audit_self_decision", "usuário bloqueado não pode decidir o próprio caso de auditoria"),
        Map.<String, String>entry("audit_user_restricted", "um usuário auditado não altera auditorias nem decide o próprio caso"),
        Map.<String, String>entry("audit_missing", "a AI AUDIT %s atribuída ao usuário não existe neste banco"),
        Map.<String, String>entry("data_rule_audit_refused", "usuário com Data Rule não pode ler AUDIT_LOG nem AUDIT_CASES"),
        Map.<String, String>entry("http_shard_not_implemented", "mover shard ainda não está implementado"),
        Map.<String, String>entry("config_insecure_password", "a senha do root é a padrão (defina AXON_ROOT_PASSWORD)"),
        Map.<String, String>entry("config_root_password_blank", "%s está em branco: defina uma senha ou remova a configuração"),
        Map.<String, String>entry("config_tls_client_auth_invalid", "AXON_TLS_CLIENT_AUTH inválido: %s (use optional ou require)"),
        Map.<String, String>entry("config_tls_client_auth_incomplete", "AXON_TLS_CLIENT_AUTH=require precisa de AXON_TLS_CERT, AXON_TLS_KEY, AXON_TLS_CA e da porta sem TLS desligada"),
        Map.<String, String>entry("config_insecure_secret", "o segredo JWT é o padrão (defina AXON_SECRET)"),
        Map.<String, String>entry("config_insecure_defaults", "recusando subir em %s com credenciais padrão: %s. Para liberar, defina AXON_ALLOW_INSECURE_DEFAULTS=true"),
        Map.<String, String>entry("auth_scope_escalation", "não é permitido criar identidade de escopo maior que o seu"),
        Map.<String, String>entry("auth_scope_forbidden", "operação fora do alcance do seu escopo"),
        Map.<String, String>entry("data_rule_live_refused", "usuário com Data Rule não pode abrir LIVE SELECT"),
        Map.<String, String>entry("event_scope_refused", "o corpo de um evento só lê e grava dados do banco da tabela (%s)"),
        Map.<String, String>entry("definition_scope_refused", "uma expressão de esquema, de política ou de LIVE só lê dados do banco da tabela (%s)"),
        Map.<String, String>entry("function_read_only", "uma função só lê dados: escrita, esquema, usuários e controle de sessão são recusados, também em subconsultas"),
        Map.<String, String>entry("database_scope_refused", "o escopo do token não alcança o banco %s"),
        Map.<String, String>entry("data_rule_export_refused", "usuário com Data Rule não pode exportar o banco"),
        Map.<String, String>entry("audit_no_author", "o caso não guarda a identidade do autor: negue o caso e peça que o comando seja repetido"),
        Map.<String, String>entry("audit_author_gone", "o autor do caso não existe mais: negue o caso"),
        Map.<String, String>entry("auth_param_reserved", "a variável $%s é reservada e não pode ser definida numa sessão autenticada"),
        Map.<String, String>entry("auth_initial_root_protected", "o usuário root inicial não pode ser apagado"),
        Map.<String, String>entry("stmt_no_table", "Time Travel exige uma tabela no FROM"),
        Map.<String, String>entry("stmt_no_wal", "Time Travel requer backend versionado (WAL)"),
        Map.<String, String>entry("stmt_tt_invalid", "Time Travel TIMESTAMP inválido: %s"),
        Map.<String, String>entry("stmt_tt_type", "Time Travel exige TIMESTAMP (datetime) ou COMMIT (number)"),
        Map.<String, String>entry("rpc_invalid", "faltam credenciais para signin"),
        Map.<String, String>entry("rpc_invalid_cred", "credenciais inválidas para signin"),
        Map.<String, String>entry("rpc_needs_ns", "DEFINE USER no escopo NAMESPACE/DATABASE exige namespace selecionado"),
        Map.<String, String>entry("rpc_needs_db", "DEFINE USER ON DATABASE exige banco selecionado"),
        Map.<String, String>entry("rpc_needs_auth", "DEFINE USER exige PASSWORD, PASSHASH ou CERTIFICATE"),
        Map.<String, String>entry("sql_keep_alive", "ok")
        ,Map.<String, String>entry("cli_unknown_command", "comando desconhecido: %s")
        ,Map.<String, String>entry("cli_ignored_flag", "flag ignorada: %s")
        ,Map.<String, String>entry("server_started", "AxonBase %s iniciado em http://%s:%d (armazenamento=%s)")
        ,Map.<String, String>entry("server_stopped_hint", "Para parar, pressione Ctrl+C")
        ,Map.<String, String>entry("server_cluster", "cluster=%s node=%s raft=%s quorum=%d/%d")
        ,Map.<String, String>entry("server_s3_restored", "Restaurado do S3 com sucesso")
        ,Map.<String, String>entry("server_s3_empty", "Nenhum backup S3 encontrado, iniciando novo")
        ,Map.<String, String>entry("server_s3_restore_refused", "a restauração do S3 pedida pela configuração falhou e o servidor não vai subir com a base incompleta: %s. Corrija a causa e suba de novo")
        ,Map.<String, String>entry("server_s3_restore_interrupted", "uma restauração do S3 parou no meio e esta base está incompleta: apague o diretório de dados e suba de novo para repetir a restauração")
        ,Map.<String, String>entry("server_s3_shutdown_error", "Erro no backup S3 durante desligamento: %s")
        ,Map.<String, String>entry("server_usage", "Uso: axonbase start [--config axonbase.conf] [--path memory|<arquivo>] [--port 8000] [--secret <segredo>] [--user root] [--pass root] [--no-auth]")
        ,Map.<String, String>entry("server_cluster_missing", "cluster_id requer node_id e raft_bind")
        ,Map.<String, String>entry("server_cluster_backend", "cluster exige backend versionado; use path=memory ou WAL")
        ,Map.<String, String>entry("server_env_path_ignored", "AXON_PATH=%s foi ignorado: a linha de comando abriu a base em %s")
        ,Map.<String, String>entry("server_raft_state_ambiguous", "há estado do Raft em %s e em %s; o nó não sobe para não escolher o errado. Deixe só o diretório atual e mova o outro para fora (docs/cluster-raft.md)")
        ,Map.<String, String>entry("server_raft_state_outside", "o estado do Raft continua em %s, fora do diretório de dados; num contêiner ele se perde ao recriar (docs/cluster-raft.md)")
        ,Map.<String, String>entry("server_raft_state_missing", "a base já tem dados, mas não há estado do Raft em %s. Se este nó veio de um contêiner recriado, pare e leia docs/cluster-raft.md antes de atualizar os demais")
        ,Map.<String, String>entry("server_truststore_adopt_failed", "não foi possível copiar os truststores do local antigo: %s")
        ,Map.<String, String>entry("server_learner_requires", "AXON_RAFT_LEARNER exige cluster_id e armazenamento em disco")
        ,Map.<String, String>entry("server_learner_restored", "learner restaurado até o índice %d a partir de %s")
        ,Map.<String, String>entry("config_invalid", "configuração inválida em %s:%d")
        ,Map.<String, String>entry("config_invalid_long", "long inválido: %s")
        ,Map.<String, String>entry("config_invalid_int", "inteiro inválido: %s")
        ,Map.<String, String>entry("config_invalid_port", "porta fora do intervalo: %s")
        ,Map.<String, String>entry("config_invalid_bool", "booleano inválido: %s")
        ,Map.<String, String>entry("server_invalid_address", "endereço inválido: %s")
        ,Map.<String, String>entry("server_no_leader", "escrita recusada: nenhum líder conhecido neste momento")
        ,Map.<String, String>entry("cert_store_required", "store JKS é obrigatório: /certificate/login/{jks}")
        ,Map.<String, String>entry("cert_scope_required", "parâmetros ns e db são obrigatórios")
        ,Map.<String, String>entry("cert_user_missing", "usuário de certificado não existe no escopo ativo")
        ,Map.<String, String>entry("cert_user_mismatch", "o usuário informado não é o identificado pelo certificado")
        ,Map.<String, String>entry("cert_fingerprint_required", "o certificado não identifica o usuário: só entra o usuário definido com o FINGERPRINT deste certificado")
        ,Map.<String, String>entry("cert_rate_limited", "Nova credencial disponível em %d segundos. Cada credencial só pode ser gerada a cada 10 minutos.")

        ,Map.<String, String>entry("audit_not_configured", "AI Audit não configurado. Defina AXON_AI_PROVIDER, AXON_AI_MODEL e AXON_AI_API_KEY.")
        ,Map.<String, String>entry("audit_rule_gen_error", "Erro ao gerar regras pela IA: %s")
        ,Map.<String, String>entry("audit_not_found", "AI AUDIT não encontrado: %s")
        ,Map.<String, String>entry("audit_case_not_found", "AUDIT CASE não encontrado: %s")
        ,Map.<String, String>entry("audit_case_resolved", "AUDIT CASE já foi resolvido (status=%s)")
        ,Map.<String, String>entry("audit_exec_error", "Erro ao executar SQL autorizado: %s")
        ,Map.<String, String>entry("audit_blocked", "Usuário bloqueado por AI Audit: %s")
        ,Map.<String, String>entry("audit_danger", "Ação bloqueada por AI Audit (%s): operação classificada como DANGER")
        ,Map.<String, String>entry("audit_warning", "Operação requer autorização através de SET AUDIT CASE")
        ,Map.<String, String>entry("audit_parse_error", "Erro ao parsear regras da IA: %s")
        ,Map.<String, String>entry("audit_invalid_rule", "Regra inválida: %s")
        ,Map.<String, String>entry("auth_user_empty", "nome de usuário não pode ser vazio")
        ,Map.<String, String>entry("auth_cert_user_password", "usuário de certificado não pode ter senha")
        ,Map.<String, String>entry("auth_user_needs_salt", "usuário com senha exige salt e hash")
        ,Map.<String, String>entry("auth_cert_empty", "certificado não pode ser vazio")
        ,Map.<String, String>entry("auth_access_empty", "nome de access não pode ser vazio")
        ,Map.<String, String>entry("auth_hash_unavailable", "SHA-256 não disponível")
        ,Map.<String, String>entry("txn_inactive", "não há transação ativa")
        ,Map.<String, String>entry("txn_index_changed", "um índice da tabela foi criado ou removido depois que a transação começou; refaça a transação")
        ,Map.<String, String>entry("audit_provider_unsupported", "Provedor de IA não suportado: %s")
        ,Map.<String, String>entry("audit_provider_error", "Erro do provedor de IA (%s): %s")
         ,Map.<String, String>entry("audit_provider_response", "resposta inesperada do provedor de IA")
         ,Map.<String, String>entry("control_kind_required", "kind do comando de controle é obrigatório")
         ,Map.<String, String>entry("control_name_required", "name do comando de controle é obrigatório")
         ,Map.<String, String>entry("control_auth_salt_hash_required", "salt e hash são obrigatórios no plano de controle")
         ,Map.<String, String>entry("control_passhash_format", "PASSHASH deve ter o formato salt:hash")
         ,Map.<String, String>entry("record_table_required", "tabela do record id não pode estar em branco")
         ,Map.<String, String>entry("record_key_required", "chave do record id não pode ser nula")
         ,Map.<String, String>entry("txn_savepoint_name_required", "savepoint sem nome")
         ,Map.<String, String>entry("txn_savepoint_not_found", "savepoint inexistente: %s")
         ,Map.<String, String>entry("txn_closed", "transação já fechada")
         ,Map.<String, String>entry("stmt_join_select", "JOIN só é válido dentro de um SELECT")
         ,Map.<String, String>entry("stmt_jks_server_only", "CREATE JKS só está disponível no servidor")
         ,Map.<String, String>entry("stmt_ns_db_required", "ns e db são obrigatórios para acessar a base")
         ,Map.<String, String>entry("stmt_scope_required", "nenhum namespace/database selecionado")
         ,Map.<String, String>entry("stmt_database_export_missing", "database não encontrada para export: %s/%s")
         ,Map.<String, String>entry("stmt_cluster_backup_invalid", "backup de cluster inválido")
         ,Map.<String, String>entry("backup_segment_header_invalid", "o arquivo não começa com um segmento de backup v2 válido")
         ,Map.<String, String>entry("backup_chain_invalid", "um incremental só restaura junto do completo e dos incrementais anteriores: o primeiro segmento precisa ser um backup completo")
         ,Map.<String, String>entry("backup_chain_broken", "cadeia de backup quebrada no segmento %d: o incremental parte da versão %d, mas o segmento anterior termina na versão %d")
         ,Map.<String, String>entry("backup_meta_missing", "segmento %d sem linha !meta")
         ,Map.<String, String>entry("backup_meta_invalid", "manifesto inválido no segmento %s")
         ,Map.<String, String>entry("backup_line_invalid", "linha inválida no segmento %d")
         ,Map.<String, String>entry("backup_truncated", "segmento %d truncado: o arquivo termina antes da linha !end")
         ,Map.<String, String>entry("backup_checksum", "checksum SHA-256 do segmento %d não confere: o arquivo foi alterado ou corrompido")
         ,Map.<String, String>entry("backup_counts_mismatch", "contagens do segmento %d não conferem com o conteúdo")
         ,Map.<String, String>entry("backup_since_ahead", "since (%d) é maior que a versão atual do motor (%d): a linhagem mudou, faça um backup completo")
         ,Map.<String, String>entry("physical_unsupported", "backup físico só existe com o armazenamento RocksDB")
         ,Map.<String, String>entry("physical_cluster", "em cluster o backup físico é criado num seguidor ou learner, não no líder nem durante eleição")
         ,Map.<String, String>entry("physical_cluster_restore", "restore e importação de backup físico só valem em nó único")
         ,Map.<String, String>entry("cluster_outcome_unknown", "desfecho desconhecido da escrita no grupo %s: ela pode ter sido confirmada ou ainda vir a ser; consulte o estado antes de repetir")
         ,Map.<String, String>entry("physical_not_found", "backup físico %d não existe")
         ,Map.<String, String>entry("physical_busy", "há operações em curso que não terminaram a tempo: tente de novo em instantes")
         ,Map.<String, String>entry("physical_failed", "falha no backup físico: %s")
         ,Map.<String, String>entry("physical_source_not_found", "a origem de importação %s não existe")
         ,Map.<String, String>entry("physical_file_not_found", "arquivo do backup físico não existe: %s")
         ,Map.<String, String>entry("physical_source_required", "a gravação de arquivo exige o parâmetro source (origem)")
         ,Map.<String, String>entry("pitr_disabled", "o journal de PITR está desligado: ligue com AXON_PITR=on")
         ,Map.<String, String>entry("pitr_invalid_instant", "instante inválido: %s (use ISO 8601, por exemplo 2026-11-26T14:32:10Z)")
         ,Map.<String, String>entry("pitr_segment_not_found", "segmento do journal não existe: %s")
         ,Map.<String, String>entry("pitr_no_base_stamp", "o backup físico %d não tem carimbo de tempo; tire um backup novo")
         ,Map.<String, String>entry("pitr_base_too_new", "o backup físico %d já contém escritas posteriores a %s: escolha um backup mais antigo")
         ,Map.<String, String>entry("pitr_unreachable", "o journal não cobre o instante pedido a partir do backup %d; último instante alcançável: %s")
         ,Map.<String, String>entry("pitr_bad_journal", "journal ilegível: %s")
         ,Map.<String, String>entry("pitr_unavailable", "AXON_PITR foi ignorado: o journal de PITR exige armazenamento RocksDB")
         ,Map.<String, String>entry("txn_active", "já existe uma transação ativa")
         ,Map.<String, String>entry("kv_scope_key_required", "kv precisa de ns, db e key")
         ,Map.<String, String>entry("stmt_live_table_required", "LIVE SELECT precisa de uma tabela como origem")
         ,Map.<String, String>entry("stmt_info_scope_unknown", "escopo INFO desconhecido: %s")
         ,Map.<String, String>entry("stmt_info_namespace_required", "INFO FOR NAMESPACE exige namespace selecionado")
         ,Map.<String, String>entry("stmt_info_table_required", "INFO FOR TABLE exige o nome da tabela")
         ,Map.<String, String>entry("stmt_table_undefined", "tabela não definida: %s")
         ,Map.<String, String>entry("stmt_saga_record_required", "SAGA via DATABASE LINK exige um record ID")
         ,Map.<String, String>entry("stmt_saga_relate_link_unsupported", "RELATE por DATABASE LINK não é suportado dentro de uma SAGA: o CANCEL não teria como desfazer a aresta")
         ,Map.<String, String>entry("stmt_database_link_missing", "database link não encontrado: %s")
         ,Map.<String, String>entry("stmt_field_type_invalid", "tipo inválido para o campo '%s': esperado %s, recebido %s")
         ,Map.<String, String>entry("stmt_column_check_other_column", "o CHECK da coluna '%s' só pode citar a própria coluna (citou '%s'). Para comparar colunas use um CHECK (...) da tabela no CREATE TABLE")
         ,Map.<String, String>entry("stmt_add_constraint_unsupported", "ALTER TABLE ... ADD CONSTRAINT não é suportado. Declare o CHECK na coluna ou como CHECK (...) no CREATE TABLE")
         ,Map.<String, String>entry("stmt_foreign_key_unsupported", "FOREIGN KEY no nível da tabela não é suportado. Use REFERENCES na própria coluna")
         ,Map.<String, String>entry("stmt_primary_key_nullable", "a coluna '%s' faz parte da chave primária e não aceita NULL")
         ,Map.<String, String>entry("stmt_define_field_not_null", "a coluna '%s' tem NOT NULL e DEFINE FIELD o retiraria. Use ALTER TABLE %s MODIFY COLUMN")
         ,Map.<String, String>entry("stmt_modify_data_mismatch", "não é possível alterar a coluna '%s': o valor do registro %s não cabe em %s. Mude a coluna para any, converta os dados e então mude para o tipo desejado")
         ,Map.<String, String>entry("stmt_modify_data_missing", "não é possível tornar a coluna '%s' NOT NULL: o registro %s não tem valor")
         ,Map.<String, String>entry("stmt_drop_column_indexed", "a coluna '%s' é usada pelo índice '%s' (ou pela partição/TTL). Remova-o antes do DROP COLUMN")
         ,Map.<String, String>entry("stmt_insert_rows", "INSERT grava objetos. Com VALUES, informe a lista de colunas: INSERT INTO tabela (a, b) VALUES (1, 2)")
         ,Map.<String, String>entry("stmt_only_many", "ONLY exige no máximo um registro e o comando alcançou %s")
         ,Map.<String, String>entry("stmt_return_unsupported", "RETURN %s não é suportado em %s. Use RETURN AFTER, RETURN NONE ou, em UPDATE, UPSERT e DELETE, RETURN BEFORE")
         ,Map.<String, String>entry("stmt_window_invalid", "%s exige um número maior ou igual a zero, recebido %s")
         ,Map.<String, String>entry("stmt_range_value", "um intervalo (a..b) só pode ser usado com IN, NOT IN ou CONTAINS")
         ,Map.<String, String>entry("stmt_variable_undefined", "variável não definida: $%s")
         ,Map.<String, String>entry("stmt_from_function", "o FROM só aceita a função type::record(tabela, chave)")
         ,Map.<String, String>entry("stmt_aggregate_in_where", "agregação não é permitida no WHERE. Use GROUP BY ou GROUP ALL com HAVING")
         ,Map.<String, String>entry("stmt_loose_field", "o campo '%s' não está agregado nem no GROUP BY")
         ,Map.<String, String>entry("stmt_having_column", "HAVING só pode usar agregados e colunas agrupadas ('%s' não está agrupada). Para filtrar registros use WHERE")
         ,Map.<String, String>entry("fn_arity", "a função %s espera %s argumento(s), recebeu %s")
         ,Map.<String, String>entry("fn_argument_type", "a função %s espera %s, recebeu %s")
         ,Map.<String, String>entry("stmt_field_type_unknown", "tipo desconhecido '%s' no campo '%s'. Tipos aceitos: any, string, int, float, number, decimal, bool, datetime, uuid, duration, bytes, array, set, object, record, record<tabela>, geometry, geometry<forma>, vector, vector<N>")
         ,Map.<String, String>entry("storage_file_corrupted", "arquivo da base ilegível: formato não reconhecido")
         ,Map.<String, String>entry("stmt_drop_column_referenced", "não é possível remover a coluna %s: ela é usada em %s; altere essa definição antes")
         ,Map.<String, String>entry("stmt_assert_failed", "assert falhou no campo '%s' com %s")
         ,Map.<String, String>entry("stmt_broken_reference", "referência quebrada: %s não existe em %s")
         ,Map.<String, String>entry("stmt_time_travel_invalid", "Time Travel TIMESTAMP inválido: %s")
         ,Map.<String, String>entry("stmt_database_link_error", "erro de database link: %s")
         ,Map.<String, String>entry("stmt_database_link_namespace", "database link exige namespace selecionado")
         ,Map.<String, String>entry("stmt_analyzer_missing", "analyzer não definido: %s")
         ,Map.<String, String>entry("stmt_analyzer_in_use", "analyzer %s está em uso pelo índice %s da tabela %s; apague o índice antes (DROP INDEX %s ON TABLE %s)")
         ,Map.<String, String>entry("stmt_access_needs_ns", "DEFINE ACCESS no escopo NAMESPACE/DATABASE exige namespace selecionado")
         ,Map.<String, String>entry("stmt_access_needs_db", "DEFINE ACCESS ON DATABASE exige banco selecionado")
         ,Map.<String, String>entry("stmt_link_needs_ns", "DEFINE DATABASE LINK exige namespace selecionado")
         ,Map.<String, String>entry("stmt_link_drop_needs_ns", "DROP DATABASE LINK exige namespace selecionado")
         ,Map.<String, String>entry("stmt_saga_missing", "SAGA não encontrada: %s")
         ,Map.<String, String>entry("stmt_saga_inactive", "não há transação SAGA ativa para a correlação: %s")
         ,Map.<String, String>entry("stmt_saga_other_name", "a SAGA %s não corresponde à correlação %s, aberta pela SAGA %s")
         ,Map.<String, String>entry("fn_conversion_invalid", "valor inválido para a conversão %s: %s")
         ,Map.<String, String>entry("audit_rules_not_stored", "a auditoria %s voltou sem regras (gravada por versão anterior): remova e crie de novo")
         ,Map.<String, String>entry("user_drop_legacy", "há um DROP USER de %s gravado por versão anterior; se o usuário ainda existir, repita o DROP USER")
         ,Map.<String, String>entry("stmt_saga_link_missing", "database link não encontrado para SAGA: %s")
         ,Map.<String, String>entry("stmt_saga_participant_failed", "participante SAGA %s falhou durante %s: %s")
         ,Map.<String, String>entry("stmt_data_rule_missing", "DATA RULE %s não encontrada")
         ,Map.<String, String>entry("stmt_division_by_zero", "divisão por zero")
         ,Map.<String, String>entry("arith_operand_type", "o operador '%s' exige números, mas recebeu %s")
         ,Map.<String, String>entry("arith_out_of_range", "resultado de '%s' fora do intervalo numérico")
         ,Map.<String, String>entry("stmt_function_unknown", "função desconhecida: %s")
         ,Map.<String, String>entry("stmt_kv_scope_required", "kv:: precisa de namespace/database selecionado")
         ,Map.<String, String>entry("stmt_kv_function_unknown", "função kv desconhecida: %s")
         ,Map.<String, String>entry("stmt_graph_scope_required", "graph:: exige namespace e database selecionados")
         ,Map.<String, String>entry("stmt_graph_record_ids_required", "graph:: exige dois record IDs")
         ,Map.<String, String>entry("stmt_graph_function_unknown", "função graph desconhecida: %s")
         ,Map.<String, String>entry("stmt_identifier_expected", "era esperado um identificador, encontrado %s")
         ,Map.<String, String>entry("stmt_unique_index_violation", "violação de índice único '%s'")
         ,Map.<String, String>entry("stmt_record_id_immutable", "o id do registro %s não pode ser alterado (recebido %s)")
         ,Map.<String, String>entry("stmt_not_null_violation", "o campo '%s' da tabela '%s' não aceita nulo nem ausência")
         ,Map.<String, String>entry("stmt_primary_key_violation", "chave primária repetida na tabela '%s' (%s)")
         ,Map.<String, String>entry("stmt_unique_index_building", "índice único '%s' em construção neste nó, repita a escrita em instantes")
         ,Map.<String, String>entry("stmt_table_check_violation", "CHECK da tabela '%s' recusou o registro: %s")
         ,Map.<String, String>entry("stmt_path_unsupported", "caminho de SET não suportado: %s")
         ,Map.<String, String>entry("stmt_path_not_object", "'%s' não é um objeto: não há campo para gravar dentro dele")
         ,Map.<String, String>entry("stmt_path_not_array", "'%s' não é uma lista: não há posição para gravar dentro dela")
         ,Map.<String, String>entry("stmt_path_index", "posição de lista inválida: %s")
         ,Map.<String, String>entry("stmt_patch_invalid", "operação PATCH inválida: %s")
         ,Map.<String, String>entry("stmt_patch_path_missing", "caminho PATCH inexistente: %s")
         ,Map.<String, String>entry("stmt_patch_test_failed", "o teste do PATCH não conferiu: %s")
         ,Map.<String, String>entry("stmt_import_too_large", "importação recusada, nada foi gravado: %d bytes passam do limite de transação de %d bytes. Divida o arquivo")
         ,Map.<String, String>entry("stmt_import_transaction_control", "importação recusada, nada foi gravado: o arquivo não pode conter %s, porque ele já entra numa transação só")
         ,Map.<String, String>entry("stmt_record_exists", "o registro %s já existe; use UPDATE ou UPSERT para alterá-lo")
         ,Map.<String, String>entry("stmt_export_edge_unreadable", "a exportação não consegue representar a aresta '%s'")
         ,Map.<String, String>entry("stmt_hash_algorithm_unavailable", "algoritmo de hash não disponível: %s")
         ,Map.<String, String>entry("fn_timezone_invalid", "fuso horário inválido: %s (use por exemplo America/Sao_Paulo ou UTC)")
         ,Map.<String, String>entry("fn_duration_invalid", "duração inválida: %s (use por exemplo 30s, 10m, 1h ou 1d)")
         ,Map.<String, String>entry("parser_having_requires_group", "HAVING exige GROUP BY ou GROUP ALL")
         ,Map.<String, String>entry("stmt_unrelate_link_unsupported", "UNRELATE ainda não funciona em DATABASE LINK")
         ,Map.<String, String>entry("stmt_relate_separator", "RELATE não aceita | no tipo da aresta, na tabela nem no id: %s")
,Map.<String, String>entry("embedding_missing", "embedding não definido: %s")
,Map.<String, String>entry("embedding_in_use", "o embedding %s é usado pelo campo %s.%s; remova ou troque o campo antes")
,Map.<String, String>entry("embedding_key_missing", "a variável de ambiente %s (chave do embedding %s) não está definida no servidor")
,Map.<String, String>entry("embedding_host_not_allowed", "o host %s não é permitido para embeddings (AXON_EMBEDDING_ALLOWED_HOSTS)")
,Map.<String, String>entry("embedding_key_env_not_allowed", "a variável de ambiente %s não pode ser chave de embedding (nomes AXON_ são reservados e AXON_EMBEDDING_ALLOWED_ENV, quando definida, lista as permitidas)")
,Map.<String, String>entry("embedding_read_argument", "sessão somente leitura: o texto do embedding precisa estar escrito na consulta ou numa variável, nunca vir do registro")
,Map.<String, String>entry("embedding_read_too_many", "sessão somente leitura: cada pedido envia no máximo %s textos diferentes ao provedor de embeddings")
,Map.<String, String>entry("embedding_read_too_long", "sessão somente leitura: o texto do embedding passa do limite de %s caracteres")
,Map.<String, String>entry("session_read_only_link", "sessão somente leitura: DATABASE LINK recusado")
,Map.<String, String>entry("audit_unplaced_case", "o caso %s foi gravado sem o banco de dados de origem e só pode ser negado; peça o comando de novo")
,Map.<String, String>entry("session_read_only_server_wide", "sessão somente leitura: esta consulta vale para o servidor inteiro e exige uma identidade de escopo ROOT")
,Map.<String, String>entry("embedding_read_busy", "sessão somente leitura: as vagas de consulta ao provedor de embeddings estão ocupadas, tente de novo")
,Map.<String, String>entry("info_root_scope", "INFO FOR ROOT exige uma identidade de escopo ROOT")
,Map.<String, String>entry("embedding_url_invalid", "URL do embedding inválida: %s (use http:// ou https://)")
,Map.<String, String>entry("embedding_http_error", "o provedor de embedding respondeu %s: %s")
,Map.<String, String>entry("embedding_unreachable", "provedor de embedding inacessível (%s): %s")
,Map.<String, String>entry("embedding_bad_response", "resposta inválida do provedor de embedding: %s")
,Map.<String, String>entry("embedding_dimension_mismatch", "o embedding %s devolveu um vetor de dimensão %s, mas foi declarado com %s")
,Map.<String, String>entry("embedding_field_type", "o campo %s com EMBEDDING precisa do tipo vector<%s> (dimensão do embedding %s)")
,Map.<String, String>entry("embedding_source_not_text", "o campo de origem %s do embedding precisa ser texto")
,Map.<String, String>entry("embedding_index_dimension", "o índice %s tem dimensão %s, mas o campo %s segue o embedding %s de dimensão %s")
,Map.<String, String>entry("embedding_input_required", "vector::embed exige um texto")
,Map.<String, String>entry("embedding_field_unknown", "o campo %s da tabela %s não segue nenhum embedding")
,Map.<String, String>entry("embedding_provider_unsupported", "provedor de embedding não suportado: %s (use http)")
         ,Map.<String, String>entry("rpc_parameters_required", "faltam parâmetros para %s")
         ,Map.<String, String>entry("rpc_kv_set_value_required", "kv_set precisa de value (ns, db, key, value)")
         ,Map.<String, String>entry("rpc_parameter_string", "parâmetro %d de %s não é uma string")
         ,Map.<String, String>entry("rpc_select_parameters_required", "faltam parâmetros para select (what, where?)")
         ,Map.<String, String>entry("rpc_select_empty", "select recebeu uma consulta vazia")
         ,Map.<String, String>entry("rpc_data_method_unsupported", "método de dados não suportado: %s")
         ,Map.<String, String>entry("rpc_identifier_string", "identificador deve ser uma string")
         ,Map.<String, String>entry("rpc_identifier_invalid", "identificador inválido: %s")
         ,Map.<String, String>entry("rpc_data_object", "dados devem ser um objeto")
         ,Map.<String, String>entry("rpc_invalid_parameters", "parâmetros inválidos: %s")
         ,Map.<String, String>entry("rpc_parse_error", "erro de parse: %s")
         ,Map.<String, String>entry("rpc_request_invalid", "Requisição RPC inválida")
         ,Map.<String, String>entry("rpc_scope_forbidden", "token sem permissão para o namespace/database selecionado")
         ,Map.<String, String>entry("rpc_query_parameters_required", "faltam parâmetros para query")
         ,Map.<String, String>entry("rpc_cert_handshake_unavailable", "handshake de certificado indisponível: servidor sem autenticação")
         ,Map.<String, String>entry("rpc_truststore_unregistered", "truststore JKS não registrado: %s")
         ,Map.<String, String>entry("rpc_live_parameters_required", "faltam parâmetros para live (tabela)")
         ,Map.<String, String>entry("rpc_kill_parameters_required", "faltam parâmetros para kill (id da live query)")
         ,Map.<String, String>entry("rpc_key_value_parameters_required", "faltam parâmetros para %s (key, value)")
         ,Map.<String, String>entry("rpc_unset_parameters_required", "faltam parâmetros para unset (key)")
         ,Map.<String, String>entry("rpc_signup_unavailable", "signup indisponível: servidor sem autenticação")
         ,Map.<String, String>entry("rpc_signup_invalid", "credenciais inválidas para signup")
         ,Map.<String, String>entry("rpc_signup_user_invalid", "credenciais inválidas para signup (user)")
         ,Map.<String, String>entry("rpc_signup_scope_required", "falta escopo (ns/db) para signup")
         ,Map.<String, String>entry("rpc_method_unsupported", "método não suportado: %s")
         ,Map.<String, String>entry("rpc_certificate_begin_parameters", "faltam parâmetros para certificate.begin (store)")
         ,Map.<String, String>entry("rpc_certificate_store_required", "store do certificado é obrigatório")
         ,Map.<String, String>entry("rpc_certificate_complete_parameters", "faltam parâmetros para certificate.complete")
         ,Map.<String, String>entry("rpc_certificate_user_required", "user deve ser um CPF ou CNPJ explícito")
         ,Map.<String, String>entry("rpc_certificate_chain_required", "cadeia DER base64 é obrigatória")
         ,Map.<String, String>entry("rpc_certificate_chain_invalid", "cadeia DER base64 inválida")
         ,Map.<String, String>entry("rpc_certificate_field_required", "%s é obrigatório em certificate.complete")
         ,Map.<String, String>entry("http_cluster_unconfigured", "cluster não configurado")
         ,Map.<String, String>entry("http_cluster_leader_required", "só um líder pode administrar membros")
         ,Map.<String, String>entry("http_body_address_required", "body precisa \"address\": \"<host:port>\"")
         ,Map.<String, String>entry("http_json_invalid", "JSON inválido")
         ,Map.<String, String>entry("http_body_object_required", "body precisa ser um objeto JSON")
         ,Map.<String, String>entry("http_truststore_fields_required", "name, path e password são obrigatórios")
         ,Map.<String, String>entry("http_shard_leader_required", "só o líder pode mover shards")
         ,Map.<String, String>entry("http_shard_fields_required", "body precisa \"ns\", \"db\" e \"to\"")
         ,Map.<String, String>entry("query_timeout", "query timeout excedido")
         ,Map.<String, String>entry("query_timeout_partial", "query timeout excedido: parte do script já tinha sido aplicada antes do prazo; os demais comandos não foram executados")
         ,Map.<String, String>entry("txn_doomed_by_timeout", "transação desfeita: um comando dela estourou o prazo de consulta")
         ,Map.<String, String>entry("query_cancelled", "consulta cancelada")
         ,Map.<String, String>entry("txn_external_not_retried", "a escrita não foi gravada, mas o comando já chamou um serviço externo: confira antes de repetir (%s)")
         ,Map.<String, String>entry("qos_queue_full", "consulta analítica recusada: a fila está cheia")
         ,Map.<String, String>entry("qos_queue_timeout", "consulta analítica recusada: nenhuma vaga em %s ms")
         ,Map.<String, String>entry("qos_budget", "consulta analítica passou do tempo máximo de %s ms")
         ,Map.<String, String>entry("admin_activity_not_found", "consulta, sessão ou transação não encontrada (talvez já tenha terminado)")
         ,Map.<String, String>entry("admin_activity_self", "não é possível encerrar a própria sessão")
         ,Map.<String, String>entry("admin_activity_root", "sessões do usuário root não podem ser encerradas por aqui")
         ,Map.<String, String>entry("admin_activity_busy", "a sessão está executando uma instrução; cancele-a antes")
         ,Map.<String, String>entry("rpc_internal_error", "erro interno: %s")
         ,Map.<String, String>entry("http_auth_success", "Autenticação concluída")
         ,Map.<String, String>entry("mcp_body_invalid", "body inválido")
         ,Map.<String, String>entry("mcp_method_required", "method obrigatório")
         ,Map.<String, String>entry("mcp_parameters_invalid", "params inválidos")
         ,Map.<String, String>entry("mcp_name_required", "name obrigatório")
         ,Map.<String, String>entry("mcp_session_not_found", "sessão MCP não encontrada")
         ,Map.<String, String>entry("mcp_tool_not_found", "tool não encontrada: %s")
         ,Map.<String, String>entry("graphql_query_empty", "query vazia")
         ,Map.<String, String>entry("rate_limit_exceeded", "limite de requisições excedido")
         ,Map.<String, String>entry("cert_challenge_invalid", "desafio de certificado inválido ou expirado")
         ,Map.<String, String>entry("cert_chain_missing", "cadeia de certificado ausente")
         ,Map.<String, String>entry("cert_x509_invalid", "certificado X.509 inválido")
         ,Map.<String, String>entry("cert_trust_anchors_missing", "JKS sem autoridades certificadoras confiáveis")
         ,Map.<String, String>entry("cert_chain_rejected", "cadeia de certificado rejeitada")
         ,Map.<String, String>entry("cert_revoked", "certificado revogado")
         ,Map.<String, String>entry("cert_revocation_unavailable", "não foi possível verificar a revogação do certificado")
         ,Map.<String, String>entry("cert_algorithm_unsupported", "algoritmo de certificado não suportado")
         ,Map.<String, String>entry("cert_signature_invalid", "assinatura de certificado inválida")
         ,Map.<String, String>entry("cert_signature_verify_failed", "não foi possível verificar assinatura de certificado")
         ,Map.<String, String>entry("auth_signup_user_invalid", "usuário inválido para signup")
         ,Map.<String, String>entry("auth_signup_user_exists", "o usuário já existe neste banco; signup não altera usuário existente")
         ,Map.<String, String>entry("cert_store_name_path_required", "nome e caminho do JKS são obrigatórios")
         ,Map.<String, String>entry("cert_store_password_required", "senha do JKS é obrigatória")
         ,Map.<String, String>entry("cert_store_load_failed", "não foi possível carregar o JKS %s")
         ,Map.<String, String>entry("jks_reload_failed", "truststore %s não pôde ser recarregado ao iniciar: %s")
         ,Map.<String, String>entry("geo_h3_unavailable", "biblioteca nativa H3 indisponível: %s")
         ,Map.<String, String>entry("geo_h3_too_many_cells", "%s geraria células demais (limite %s)")
        ,Map.<String, String>entry("value_string_null", "valor de string não pode ser nulo")
        ,Map.<String, String>entry("value_uuid_null", "valor de UUID não pode ser nulo")
        ,Map.<String, String>entry("value_datetime_null", "valor de datetime não pode ser nulo")
        ,Map.<String, String>entry("value_type_mismatch", "esperado %s, mas era %s")
        ,Map.<String, String>entry("value_record_table_blank", "tabela do record id não pode estar em branco")
        ,Map.<String, String>entry("value_record_key_null", "chave do record id não pode ser nula")
        ,Map.<String, String>entry("value_duration_empty", "duração vazia")
        ,Map.<String, String>entry("value_duration_unexpected_syntax", "sintaxe inesperada em '%s'")
        ,Map.<String, String>entry("value_duration_invalid", "duração inválida: '%s'")
        ,Map.<String, String>entry("json_parse_error", "erro JSON: %s")
        ,Map.<String, String>entry("json_extra_content", "conteúdo extra após o valor JSON")
        ,Map.<String, String>entry("json_unexpected_end", "fim inesperado da entrada")
        ,Map.<String, String>entry("json_expected_object_key", "esperada string como chave de objeto")
        ,Map.<String, String>entry("json_expected_object_separator", "esperado ',' ou '}' no objeto")
        ,Map.<String, String>entry("json_invalid_decimal", "decimal inválido")
        ,Map.<String, String>entry("json_invalid_base64", "bytes Base64 inválidos")
        ,Map.<String, String>entry("json_invalid_datetime", "datetime inválido")
        ,Map.<String, String>entry("json_invalid_uuid", "UUID inválido")
        ,Map.<String, String>entry("json_invalid_record", "record inválido: %s")
        ,Map.<String, String>entry("json_expected_array_separator", "esperado ',' ou ']' no array")
        ,Map.<String, String>entry("json_invalid_number", "número JSON inválido: %s")
        ,Map.<String, String>entry("json_invalid_number_empty", "número JSON inválido")
        ,Map.<String, String>entry("json_truncated_unicode_escape", "escape Unicode truncado")
        ,Map.<String, String>entry("json_invalid_unicode_escape", "escape Unicode inválido")
        ,Map.<String, String>entry("json_invalid_escape", "escape JSON inválido: \\%s")
        ,Map.<String, String>entry("json_unterminated_string", "string JSON não terminada")
        ,Map.<String, String>entry("json_invalid_literal", "literal JSON inválido")
        ,Map.<String, String>entry("json_expected_character", "esperado '%s', mas era '%s'")
        ,Map.<String, String>entry("lexer_unterminated_block_comment", "comentário de bloco não fechado")
        ,Map.<String, String>entry("lexer_unterminated_string", "string não fechada")
        ,Map.<String, String>entry("lexer_unterminated_identifier", "identificador não fechado")
        ,Map.<String, String>entry("lexer_unnamed_parameter", "parâmetro sem nome")
        ,Map.<String, String>entry("lexer_unknown_duration_unit", "unidade de duração desconhecida: %s")
        ,Map.<String, String>entry("lexer_unexpected_character", "caractere inesperado '%s'")
        ,Map.<String, String>entry("lexer_parse_error", "erro de análise léxica na posição %d: %s")
        ,Map.<String, String>entry("parser_expected_token", "esperado %s na posição %d, mas apareceu '%s'")
        ,Map.<String, String>entry("parser_expected_keyword", "esperada a palavra-chave '%s' na posição %d")
        ,Map.<String, String>entry("parser_unexpected_statement", "sentença inesperada na posição %d: '%s'")
        ,Map.<String, String>entry("parser_unexpected_describe", "DESCRIBE inesperado na posição %d: '%s'")
        ,Map.<String, String>entry("parser_unexpected_remove", "REMOVE inesperado na posição %d: '%s'")
        ,Map.<String, String>entry("parser_show_data_expected_rules", "SHOW DATA esperava RULES na posição %d")
        ,Map.<String, String>entry("parser_unexpected_show", "SHOW inesperado na posição %d: '%s'")
        ,Map.<String, String>entry("parser_expected_word", "esperada a palavra '%s' na posição %d")
        ,Map.<String, String>entry("parser_create_data_expected_rule", "CREATE DATA esperava RULE na posição %d")
        ,Map.<String, String>entry("parser_select_expected_from", "SELECT esperava FROM")
        ,Map.<String, String>entry("parser_join_expected_condition", "JOIN ON esperava '<campo> = <campo>'")
        ,Map.<String, String>entry("parser_time_travel_expected_selector", "AT/BEFORE exige TIMESTAMP, COMMIT ou STATEMENT na posição %d")
        ,Map.<String, String>entry("parser_live_expected_select", "LIVE SELECT esperava um SELECT")
        ,Map.<String, String>entry("parser_explain_expected_select", "EXPLAIN esperava um SELECT")
        ,Map.<String, String>entry("parser_unknown_permission_action", "ação de permissão não reconhecida: %s")
        ,Map.<String, String>entry("parser_define_user_expected_credential", "DEFINE USER exige PASSWORD, PASSHASH ou CERTIFICATE")
        ,Map.<String, String>entry("parser_unexpected_define", "DEFINE inesperado na posição %d: '%s'")
        ,Map.<String, String>entry("parser_drop_data_expected_rule", "DROP DATA esperava RULE na posição %d")
        ,Map.<String, String>entry("parser_unexpected_drop", "DROP inesperado na posição %d: '%s'")
         ,Map.<String, String>entry("parser_delete_table", "DELETE TABLE não existe: use DROP TABLE %s para remover a tabela, ou DELETE %s para apagar os registros")
        ,Map.<String, String>entry("parser_invalid_auth_target", "DEFINE USER/ACCESS exige ON ROOT, ON NAMESPACE ou ON DATABASE")
        ,Map.<String, String>entry("parser_invalid_info", "INFO inválido na posição %d")
        ,Map.<String, String>entry("parser_invalid_audit_case_status", "SET AUDIT CASE espera AUTHORIZED ou DENIED, mas apareceu '%s'")
        ,Map.<String, String>entry("parser_invalid_record_key", "chave de record inválida na posição %d: '%s'")
        ,Map.<String, String>entry("parser_unexpected_expression", "expressão inesperada na posição %d: '%s'")
        ,Map.<String, String>entry("parser_invalid_literal", "literal inválido na posição %d")
        ,Map.<String, String>entry("parser_join_outside_select", "JOIN só é válido dentro de um SELECT")
,Map.<String, String>entry("parser_define_user_credential_count", "DEFINE USER exige exatamente um entre PASSWORD, PASSHASH ou CERTIFICATE")
          ,Map.<String, String>entry("parser_fingerprint_requires_certificate", "FINGERPRINT exige CERTIFICATE")
          ,Map.<String, String>entry("parser_unexpected_alter", "ALTER inesperado na posição %d: '%s'")
          ,Map.<String, String>entry("parser_alter_table_no_ops", "ALTER TABLE exige ao menos uma operação (ADD, DROP, MODIFY COLUMN)")
          ,Map.<String, String>entry("parser_unexpected_create", "CREATE inesperado na posição %d: '%s'")
          ,Map.<String, String>entry("stmt_field_missing", "campo '%s' não encontrado na tabela '%s'")
          ,Map.<String, String>entry("stmt_index_missing", "índice '%s' não encontrado")
          ,Map.<String, String>entry("stmt_index_missing_on_table", "índice %s não definido na tabela %s")
          ,Map.<String, String>entry("stmt_event_missing", "evento '%s' não encontrado")
          ,Map.<String, String>entry("live_needs_channel", "LIVE SELECT precisa de um canal para os avisos: use o WebSocket (/rpc/ws)")
          ,Map.<String, String>entry("stmt_fetch_unknown", "FETCH %s: a consulta não tem essa coluna")
          ,Map.<String, String>entry("stmt_graph_direction", "sentido inválido: '%s' (use out, in ou both)")
          ,Map.<String, String>entry("parser_no_timeout", "a cláusula TIMEOUT não existe")
          ,Map.<String, String>entry("stmt_event_exists", "o evento %s já existe na tabela %s com outra definição; use DROP EVENT antes")
          ,Map.<String, String>entry("stmt_index_exists", "o índice %s já existe na tabela %s com outra definição; use DROP INDEX antes")
          ,Map.<String, String>entry("stmt_index_no_column", "índice %s: a coluna %s não existe na tabela %s")
          ,Map.<String, String>entry("stmt_index_no_table", "índice %s: a tabela %s não existe")
          ,Map.<String, String>entry("stmt_drop_ambiguous", "há mais de um %s chamado %s; diga a tabela com ON TABLE")
          ,Map.<String, String>entry("stmt_join_column", "em consulta com JOIN escreva tabela.coluna: '%s' não identifica a tabela")
          ,Map.<String, String>entry("stmt_join_alias", "%s aparece mais de uma vez no JOIN; dê um apelido diferente a cada uma")
          ,Map.<String, String>entry("stmt_join_on", "a condição ON do JOIN deve ser tabela.campo = tabelaJuntada.campo")
          ,Map.<String, String>entry("stmt_join_kind", "%s JOIN não é suportado; use JOIN ou LEFT JOIN")
          ,Map.<String, String>entry("stmt_join_fetch", "FETCH não é aceito em consulta com JOIN")
          ,Map.<String, String>entry("stmt_no_history", "consulta histórica (AT ou BEFORE) indisponível: o Time Travel está desligado neste banco de dados. Ligue com ALTER DATABASE SET TIME TRAVEL true")
          ,Map.<String, String>entry("stmt_tt_unsupported_storage", "este armazenamento não guarda histórico de versões; o Time Travel exige o armazenamento em disco (RocksDB) ou em memória")
          ,Map.<String, String>entry("stmt_tt_before_since", "o histórico deste banco de dados só vale a partir de %s; o instante pedido é anterior")
          ,Map.<String, String>entry("stmt_tt_future", "o instante pedido (%s) está no futuro")
          ,Map.<String, String>entry("stmt_tt_selector", "AT/BEFORE com %s ainda não é suportado; use TIMESTAMP")
          ,Map.<String, String>entry("stmt_tt_partitioned", "o Time Travel ainda não funciona em tabela particionada")
          ,Map.<String, String>entry("stmt_tt_unsupported_here", "AT e BEFORE não funcionam em %s")
          ,Map.<String, String>entry("stmt_tt_retention", "RETENTION inválida: informe uma duração positiva, por exemplo 7d ou 12h")
          ,Map.<String, String>entry("parser_time_travel_flag", "SET TIME TRAVEL espera true ou false")
         ,Map.<String, String>entry("backup_s3_uri_required", "URI deve começar com s3://")
         ,Map.<String, String>entry("backup_s3_upload_failed", "erro S3 no upload: %s")
         ,Map.<String, String>entry("backup_s3_upload_stream_failed", "erro S3 no upload stream: %s")
         ,Map.<String, String>entry("backup_s3_download_failed", "erro S3 no download: %s")
         ,Map.<String, String>entry("backup_s3_list_failed", "erro S3 no listObjects: %s")
         ,Map.<String, String>entry("backup_s3_delete_failed", "erro S3 no deleteObject: %s")
         ,Map.<String, String>entry("backup_s3_connection_failed", "erro S3 abrindo conexão com %s: %s")
         ,Map.<String, String>entry("backup_s3_signature_failed", "erro na assinatura AWS V4: %s")
         ,Map.<String, String>entry("backup_s3_operation_failed", "erro S3 no %s: %d %s")
         ,Map.<String, String>entry("backup_encrypt_failed", "falha na encriptação do backup: %s")
         ,Map.<String, String>entry("backup_encryption_key_required", "backup encriptado exige AXON_S3_ENCRYPT_KEY")
         ,Map.<String, String>entry("backup_encrypted_payload_missing", "backup encriptado sem payload")
         ,Map.<String, String>entry("backup_encrypted_nonce_missing", "backup encriptado corrompido (nonce ausente)")
         ,Map.<String, String>entry("backup_decrypt_failed", "falha na decriptação do backup: %s")
         ,Map.<String, String>entry("crypto_sha256_unavailable", "SHA-256 indisponível")
         ,Map.<String, String>entry("crypto_hmac_sha256_unavailable", "HmacSHA256 indisponível")
         ,Map.<String, String>entry("database_link_query_failed", "consulta de database link falhou: HTTP %d %s")
         ,Map.<String, String>entry("database_link_unknown_error", "erro desconhecido")
         ,Map.<String, String>entry("database_link_remote_error", "erro remoto de database link: %s")
         ,Map.<String, String>entry("database_link_connection_failed", "conexão de database link falhou: %s")
         ,Map.<String, String>entry("saga_compensation_link_missing", "database link não encontrado para compensação: %s")
         ,Map.<String, String>entry("saga_compensation_refused", "passo de SAGA não pode ser compensado com segurança: %s")
         ,Map.<String, String>entry("saga_compensation_only", "a sessão de compensação de SAGA só executa a própria compensação")
         ,Map.<String, String>entry("saga_scope_refused", "o escopo do token não alcança a SAGA %s")
         ,Map.<String, String>entry("saga_compensation_not_applied", "o participante %s não removeu o registro: a compensação continua pendente")
         ,Map.<String, String>entry("storage_version_conflict", "conflito de versão na chave '%s'")
         ,Map.<String, String>entry("write_wait_expired", "outra escrita segurou estes dados por mais de %s segundos: repita o comando")
         ,Map.<String, String>entry("storage_phantom_read", "leitura fantasma no prefixo '%s': '%s'")
         ,Map.<String, String>entry("rocksdb_open_failed", "falha ao abrir RocksDB em %s")
         ,Map.<String, String>entry("rocksdb_column_family_missing", "família de colunas '%s' não encontrada na base existente")
         ,Map.<String, String>entry("cluster_node_id_required", "node_id e cluster_id são obrigatórios")
         ,Map.<String, String>entry("cluster_address_invalid", "endereço inválido: %s")
         ,Map.<String, String>entry("cluster_database_group_missing", "database sem grupo: %s/%s")
         ,Map.<String, String>entry("cluster_local_member_missing", "membro local ausente")
         ,Map.<String, String>entry("cluster_members_required", "grupo precisa de membros")
         ,Map.<String, String>entry("cluster_node_unknown", "nó desconhecido %s")
         ,Map.<String, String>entry("cluster_group_required", "precisa de ao menos um grupo")
         ,Map.<String, String>entry("cluster_raft_payload_invalid", "payload Raft inválido")
         ,Map.<String, String>entry("cluster_raft_append_legacy", "payload Append legado")
         ,Map.<String, String>entry("cluster_raft_append_invalid", "append Raft inválido")
         ,Map.<String, String>entry("cluster_raft_listener_failed", "listener Raft falhou")
         ,Map.<String, String>entry("jwt_sign_failed", "erro ao assinar JWT")
         ,Map.<String, String>entry("cert_x509_unavailable", "X.509 indisponível")
          ,Map.<String, String>entry("cert_fingerprint_failed", "não foi possível calcular fingerprint")
          ,Map.<String, String>entry("jdbc_connection_failed", "erro ao conectar: %s")
          ,Map.<String, String>entry("jdbc_prepare_call_unsupported", "prepareCall não é suportado")
          ,Map.<String, String>entry("jdbc_connection_closed", "conexão fechada ou WebSocket desconectado")
          ,Map.<String, String>entry("jdbc_execute_failed", "erro ao executar: %s")
          ,Map.<String, String>entry("jdbc_unwrap_unsupported", "unwrap não suportado para %s")
          ,Map.<String, String>entry("jdbc_join_saga_failed", "falha ao entrar na saga %s: %s")
          ,Map.<String, String>entry("jdbc_leave_saga_failed", "falha ao sair da saga")
          ,Map.<String, String>entry("jdbc_driver_registration_failed", "erro ao registrar driver JDBC AxonBase")
          ,Map.<String, String>entry("jdbc_invalid_identifier", "identificador SQL inválido: %s")
          ,Map.<String, String>entry("jdbc_statement_closed", "statement fechado")
          ,Map.<String, String>entry("jdbc_param_not_set", "parâmetro %d não definido")
          ,Map.<String, String>entry("jdbc_batch_failed", "falha no comando %d do lote: %s")
          ,Map.<String, String>entry("jdbc_batch_query_refused", "consulta que devolve linhas não é aceita em lote")
          ,Map.<String, String>entry("jdbc_batch_sql_on_prepared", "addBatch(String) não vale para PreparedStatement; defina os parâmetros e chame addBatch()")
          ,Map.<String, String>entry("jdbc_feature_unsupported", "recurso não suportado pelo driver JDBC do AxonBase: %s")
          ,Map.<String, String>entry("jdbc_param_invalid_index", "índice de parâmetro inválido: %d")
          ,Map.<String, String>entry("jdbc_parent_logger_unsupported", "getParentLogger não é suportado")
          ,Map.<String, String>entry("sdk_connect_failed", "falha ao conectar a %s: %s: %s")
          ,Map.<String, String>entry("sdk_certificate_begin_response_invalid", "resposta certificate.begin inválida")
          ,Map.<String, String>entry("sdk_certificate_complete_response_invalid", "resposta certificate.complete inválida")
          ,Map.<String, String>entry("sdk_websocket_closed", "conexão WebSocket não está aberta")
          ,Map.<String, String>entry("sdk_send_failed", "erro ao enviar %s")
          ,Map.<String, String>entry("sdk_call_timeout", "tempo esgotado na chamada %s")
          ,Map.<String, String>entry("sdk_call_interrupted", "chamada interrompida")
          ,Map.<String, String>entry("sdk_call_execution_failed", "erro de execução em %s")
          ,Map.<String, String>entry("sdk_rpc_response_invalid", "resposta RPC não é um objeto")
          ,Map.<String, String>entry("sdk_server_error", "erro do servidor: %s")
          ,Map.<String, String>entry("sdk_saga_already_begun", "SAGA já iniciada: %s")
          ,Map.<String, String>entry("sdk_saga_begin_failed", "falha ao iniciar SAGA: %s")
          ,Map.<String, String>entry("sdk_saga_not_begun", "SAGA não iniciada")
          ,Map.<String, String>entry("sdk_saga_already_finished", "SAGA já finalizada")
          ,Map.<String, String>entry("sdk_saga_commit_failed", "falha ao confirmar SAGA: %s")
          ,Map.<String, String>entry("sdk_transaction_already_begun", "transação já iniciada: %s")
          ,Map.<String, String>entry("sdk_transaction_not_begun", "transação não iniciada")
          ,Map.<String, String>entry("sdk_transaction_already_finished", "transação já finalizada")
          ,Map.<String, String>entry("sdk_axon_required", "axon não pode ser nulo")
          ,Map.<String, String>entry("sdk_correlation_id_required", "correlationId não pode ser nulo")
          ,Map.<String, String>entry("sdk_migration_directory_not_found", "diretório de migrações não encontrado: %s")
          ,Map.<String, String>entry("sdk_migration_read_failed", "falha ao ler migração: %s")
          ,Map.<String, String>entry("sdk_migration_checksum_changed", "checksum da migração alterado: %s")
          ,Map.<String, String>entry("sdk_migration_duplicate_version", "versão de migração duplicada: %s")
          ,Map.<String, String>entry("spring_saga_scope_required", "sagaScope não pode ser nulo")
          ,Map.<String, String>entry("spring_transaction_manager_required", "transactionManager não pode ser nulo")
          ,Map.<String, String>entry("spring_work_required", "work não pode ser nulo")
          ,Map.<String, String>entry("spring_saga_name_required", "sagaName não pode estar em branco")
          ,Map.<String, String>entry("spring_correlation_id_blank", "correlationId não pode estar em branco")
          ,Map.<String, String>entry("spring_no_active_saga", "nenhuma SAGA ativa para a correlação: %s")
          ,Map.<String, String>entry("spring_datasource_required", "dataSource não pode ser nulo")
          ,Map.<String, String>entry("spring_join_saga_failed", "falha ao entrar na saga para correlação: %s")
          ,Map.<String, String>entry("spring_ws_insecure_url", "URL insegura: use wss:// para conexões autenticadas")

    );

    private static final Map<String, String> EN = Map.<String, String>ofEntries(
        Map.<String, String>entry("cert_login_title", "Certificate Login"),
        Map.<String, String>entry("cert_login_heading", "Digital Certificate Login"),
        Map.<String, String>entry("cert_login_eyebrow", "AxonBase Secure Access"),
        Map.<String, String>entry("cert_login_subtitle", "Certificate validated. Use this temporary credential to start a secure session."),
        Map.<String, String>entry("cert_credential_ready", "Credential ready"),
        Map.<String, String>entry("cert_credential_unavailable", "Credential unavailable"),
        Map.<String, String>entry("cert_verified", "Verified"),
        Map.<String, String>entry("cert_expires_template", "Expires in __SECONDS__ seconds"),
        Map.<String, String>entry("cert_connection", "JDBC connection"),
        Map.<String, String>entry("cert_copy_user", "Copy User"),
        Map.<String, String>entry("cert_copy_password", "Copy Password"),
        Map.<String, String>entry("cert_copied", "Copied!"),
        Map.<String, String>entry("cert_user_label", "User (CPF/CNPJ)"),
        Map.<String, String>entry("cert_password_label", "Temporary Password"),
        Map.<String, String>entry("cert_expires", "Expires in %d seconds"),
        Map.<String, String>entry("cert_instructions", "Instructions for DataGrip / JDBC"),
        Map.<String, String>entry("cert_url_label", "URL"),
        Map.<String, String>entry("cert_user_field", "User"),
        Map.<String, String>entry("cert_password_field", "Password"),
        Map.<String, String>entry("cert_ns_db", "Namespace and Database: choose the scope where the user is registered."),
        Map.<String, String>entry("cert_no_chain", "This endpoint requires a digital certificate via mutual TLS (mTLS).<br><br>Configure the server with <code>AXON_TLS_CERT</code>, <code>AXON_TLS_KEY</code> and <code>AXON_TLS_CA</code> pointing to the JKS truststore.<br><br>Alternatively, use the RPC client with:<br><code>certificate.begin</code> and <code>certificate.complete</code>"),
        Map.<String, String>entry("cert_no_user", "Certificate validated, but could not extract CPF/CNPJ automatically."),
        Map.<String, String>entry("cert_invalid_cpf", "Invalid CPF/CNPJ: %s"),
        Map.<String, String>entry("cert_confirm", "Confirm"),
        Map.<String, String>entry("cert_type_cpf", "Enter CPF or CNPJ:"),
        Map.<String, String>entry("cert_error", "Error: %s"),
        Map.<String, String>entry("cert_store_not_found", "Truststore JKS <strong>%s</strong> not found. Register it via POST /admin/truststores."),
        Map.<String, String>entry("auth_invalid", "invalid credentials"),
        Map.<String, String>entry("auth_required", "user not authenticated"),
        Map.<String, String>entry("auth_forbidden", "administration requires ROOT authentication"),
        Map.<String, String>entry("auth_role_required", "operation requires the %s role"),
        Map.<String, String>entry("session_read_only", "read-only session: write refused"),
        Map.<String, String>entry("admin_restore_line_too_long", "backup line longer than %s bytes"),
        Map.<String, String>entry("admin_restore_body_too_large", "backup body exceeds the accepted limit"),
        Map.<String, String>entry("http_role_cap_invalid", "invalid Axon-Role-Cap: %s (use viewer or operator)"),
        Map.<String, String>entry("admin_invalid_backup_type", "invalid backup type: use auto or full"),
        Map.<String, String>entry("admin_backup_unconfigured", "S3 backup is not configured"),
        Map.<String, String>entry("admin_backup_running", "a backup is already running"),
        Map.<String, String>entry("admin_restore_confirm", "confirm the restore with confirm=true"),
        Map.<String, String>entry("admin_restore_cluster", "restoring through this API is not supported in a cluster"),
        Map.<String, String>entry("admin_restore_not_empty", "storage has data; use force=true to overwrite"),
        Map.<String, String>entry("admin_restore_failed", "the restore failed"),
        Map.<String, String>entry("admin_internal_error", "internal error"),
        Map.<String, String>entry("admin_invalid_name", "invalid name: use letters, digits and underscore, starting with a letter"),
        Map.<String, String>entry("admin_invalid_scope", "invalid scope: use ROOT, NAMESPACE or DATABASE"),
        Map.<String, String>entry("admin_invalid_role", "invalid role"),
        Map.<String, String>entry("admin_scope_params_required", "provide ns and db according to the scope"),
        Map.<String, String>entry("admin_invalid_expiry", "expiresInDays must be between 1 and 3650"),
        Map.<String, String>entry("admin_invalid_status", "invalid status"),
        Map.<String, String>entry("admin_invalid_decision", "invalid decision: use AUTHORIZED or DENIED"),
        Map.<String, String>entry("admin_invalid_from", "invalid from parameter: use RFC 3339 or epoch milliseconds"),
        Map.<String, String>entry("admin_multipart_required", "send multipart/form-data with name, password and file"),
        Map.<String, String>entry("admin_invalid_days", "days must be an integer"),
        Map.<String, String>entry("admin_invalid_field", "invalid field: %s"),
        Map.<String, String>entry("admin_param_required", "required parameter: %s"),
        Map.<String, String>entry("admin_invalid_limit", "limit must be a positive integer"),
        Map.<String, String>entry("admin_invalid_since", "since must be an RFC 3339 instant"),
        Map.<String, String>entry("backup_stream_truncated", "encrypted backup is truncated or empty"),
        Map.<String, String>entry("admin_invalid_export_type", "invalid export type: use full or incremental"),
        Map.<String, String>entry("admin_invalid_since_version", "since must be the version (positive integer) returned in X-Axon-Backup-Version"),
        Map.<String, String>entry("admin_backup_stream_invalid", "the body is not a valid .axbak backup: %s"),
        Map.<String, String>entry("admin_field_required", "required field: %s"),
        Map.<String, String>entry("admin_not_found", "resource not found"),
        Map.<String, String>entry("audit_self_decision", "a blocked user cannot decide their own audit case"),
        Map.<String, String>entry("audit_user_restricted", "an audited user cannot change audits or decide their own case"),
        Map.<String, String>entry("audit_missing", "the AI AUDIT %s assigned to the user does not exist in this database"),
        Map.<String, String>entry("data_rule_audit_refused", "a user with a data rule cannot read AUDIT_LOG or AUDIT_CASES"),
        Map.<String, String>entry("http_shard_not_implemented", "moving shards is not implemented yet"),
        Map.<String, String>entry("config_insecure_password", "the root password is the default (set AXON_ROOT_PASSWORD)"),
        Map.<String, String>entry("config_root_password_blank", "%s is blank: set a password or remove the setting"),
        Map.<String, String>entry("config_tls_client_auth_invalid", "invalid AXON_TLS_CLIENT_AUTH: %s (use optional or require)"),
        Map.<String, String>entry("config_tls_client_auth_incomplete", "AXON_TLS_CLIENT_AUTH=require needs AXON_TLS_CERT, AXON_TLS_KEY, AXON_TLS_CA and the plain port turned off"),
        Map.<String, String>entry("config_insecure_secret", "the JWT secret is the default (set AXON_SECRET)"),
        Map.<String, String>entry("config_insecure_defaults", "refusing to start on %s with default credentials: %s. To allow it, set AXON_ALLOW_INSECURE_DEFAULTS=true"),
        Map.<String, String>entry("auth_scope_escalation", "creating an identity with a broader scope than your own is not allowed"),
        Map.<String, String>entry("auth_scope_forbidden", "this operation is outside your scope"),
        Map.<String, String>entry("data_rule_live_refused", "a user with a data rule cannot open LIVE SELECT"),
        Map.<String, String>entry("event_scope_refused", "an event body only reads and writes data of the table's database (%s)"),
        Map.<String, String>entry("definition_scope_refused", "a schema, policy or LIVE expression only reads data of the table's database (%s)"),
        Map.<String, String>entry("function_read_only", "a function only reads data: writes, schema, users and session control are refused, also in subqueries"),
        Map.<String, String>entry("database_scope_refused", "the token scope does not reach the database %s"),
        Map.<String, String>entry("data_rule_export_refused", "a user with a data rule cannot export the database"),
        Map.<String, String>entry("audit_no_author", "the case does not store its author: deny it and ask for the command to be sent again"),
        Map.<String, String>entry("audit_author_gone", "the author of this case no longer exists: deny the case"),
        Map.<String, String>entry("auth_param_reserved", "the variable $%s is reserved and cannot be set in an authenticated session"),
        Map.<String, String>entry("auth_initial_root_protected", "the initial root user cannot be dropped"),
        Map.<String, String>entry("stmt_no_table", "Time Travel requires a table in FROM"),
        Map.<String, String>entry("stmt_no_wal", "Time Travel requires a versioned backend (WAL)"),
        Map.<String, String>entry("stmt_tt_invalid", "Time Travel invalid TIMESTAMP: %s"),
        Map.<String, String>entry("stmt_tt_type", "Time Travel requires TIMESTAMP (datetime) or COMMIT (number)"),
        Map.<String, String>entry("rpc_invalid", "missing credentials for signin"),
        Map.<String, String>entry("rpc_invalid_cred", "invalid credentials for signin"),
        Map.<String, String>entry("rpc_needs_ns", "DEFINE USER in NAMESPACE/DATABASE scope requires a selected namespace"),
        Map.<String, String>entry("rpc_needs_db", "DEFINE USER ON DATABASE requires a selected database"),
        Map.<String, String>entry("rpc_needs_auth", "DEFINE USER requires PASSWORD, PASSHASH or CERTIFICATE"),
        Map.<String, String>entry("sql_keep_alive", "ok")
        ,Map.<String, String>entry("cli_unknown_command", "unknown command: %s")
        ,Map.<String, String>entry("cli_ignored_flag", "ignored flag: %s")
        ,Map.<String, String>entry("server_started", "AxonBase %s started at http://%s:%d (storage=%s)")
        ,Map.<String, String>entry("server_stopped_hint", "To stop, press Ctrl+C")
        ,Map.<String, String>entry("server_cluster", "cluster=%s node=%s raft=%s quorum=%d/%d")
        ,Map.<String, String>entry("server_s3_restored", "Restored successfully from S3")
        ,Map.<String, String>entry("server_s3_empty", "No S3 backup found, starting a new database")
        ,Map.<String, String>entry("server_s3_restore_refused", "the S3 restore requested by the configuration failed and the server will not start with an incomplete database: %s. Fix the cause and start again")
        ,Map.<String, String>entry("server_s3_restore_interrupted", "an S3 restore stopped halfway and this database is incomplete: delete the data directory and start again to repeat the restore")
        ,Map.<String, String>entry("server_s3_shutdown_error", "S3 backup error during shutdown: %s")
        ,Map.<String, String>entry("server_usage", "Usage: axonbase start [--config axonbase.conf] [--path memory|<file>] [--port 8000] [--secret <secret>] [--user root] [--pass root] [--no-auth]")
        ,Map.<String, String>entry("server_cluster_missing", "cluster_id requires node_id and raft_bind")
        ,Map.<String, String>entry("server_cluster_backend", "cluster requires a versioned backend; use path=memory or WAL")
        ,Map.<String, String>entry("server_env_path_ignored", "AXON_PATH=%s was ignored: the command line opened the database at %s")
        ,Map.<String, String>entry("server_raft_state_ambiguous", "Raft state exists in both %s and %s; the node will not start rather than pick the wrong one. Keep only the current directory and move the other away (docs/cluster-raft.md)")
        ,Map.<String, String>entry("server_raft_state_outside", "Raft state is still in %s, outside the data directory; in a container it is lost on recreation (docs/cluster-raft.md)")
        ,Map.<String, String>entry("server_raft_state_missing", "the database already has data but there is no Raft state in %s. If this node comes from a recreated container, stop and read docs/cluster-raft.md before updating the others")
        ,Map.<String, String>entry("server_truststore_adopt_failed", "could not copy the truststores from the old location: %s")
        ,Map.<String, String>entry("server_learner_requires", "AXON_RAFT_LEARNER requires cluster_id and on-disk storage")
        ,Map.<String, String>entry("server_learner_restored", "learner restored to index %d from %s")
        ,Map.<String, String>entry("config_invalid", "invalid configuration at %s:%d")
        ,Map.<String, String>entry("config_invalid_long", "invalid long: %s")
        ,Map.<String, String>entry("config_invalid_int", "invalid integer: %s")
        ,Map.<String, String>entry("config_invalid_port", "port out of range: %s")
        ,Map.<String, String>entry("config_invalid_bool", "invalid boolean: %s")
        ,Map.<String, String>entry("server_invalid_address", "invalid address: %s")
        ,Map.<String, String>entry("server_no_leader", "write rejected: no leader is currently known")
        ,Map.<String, String>entry("cert_store_required", "JKS store is required: /certificate/login/{jks}")
        ,Map.<String, String>entry("cert_scope_required", "ns and db parameters are required")
        ,Map.<String, String>entry("cert_user_missing", "certificate user does not exist in the active scope")
        ,Map.<String, String>entry("cert_user_mismatch", "the given user is not the one identified by the certificate")
        ,Map.<String, String>entry("cert_fingerprint_required", "the certificate does not identify the user: only a user defined with the FINGERPRINT of this certificate may sign in")
        ,Map.<String, String>entry("cert_rate_limited", "New credential available in %d seconds. Each credential can only be generated every 10 minutes.")

        ,Map.<String, String>entry("audit_not_configured", "AI Audit not configured. Set AXON_AI_PROVIDER, AXON_AI_MODEL and AXON_AI_API_KEY.")
        ,Map.<String, String>entry("audit_rule_gen_error", "Error generating rules with AI: %s")
        ,Map.<String, String>entry("audit_not_found", "AI AUDIT not found: %s")
        ,Map.<String, String>entry("audit_case_not_found", "AUDIT CASE not found: %s")
        ,Map.<String, String>entry("audit_case_resolved", "AUDIT CASE already resolved (status=%s)")
        ,Map.<String, String>entry("audit_exec_error", "Error executing authorized SQL: %s")
        ,Map.<String, String>entry("audit_blocked", "User blocked by AI Audit: %s")
        ,Map.<String, String>entry("audit_danger", "Action blocked by AI Audit (%s): operation classified as DANGER")
        ,Map.<String, String>entry("audit_warning", "Operation requires authorization via SET AUDIT CASE")
        ,Map.<String, String>entry("audit_parse_error", "Error parsing AI rules: %s")
        ,Map.<String, String>entry("audit_invalid_rule", "Invalid rule: %s")
        ,Map.<String, String>entry("auth_user_empty", "username cannot be empty")
        ,Map.<String, String>entry("auth_cert_user_password", "certificate user cannot have a password")
        ,Map.<String, String>entry("auth_user_needs_salt", "password user requires salt and hash")
        ,Map.<String, String>entry("auth_cert_empty", "certificate cannot be empty")
        ,Map.<String, String>entry("auth_access_empty", "access name cannot be empty")
        ,Map.<String, String>entry("auth_hash_unavailable", "SHA-256 unavailable")
        ,Map.<String, String>entry("txn_inactive", "no active transaction")
        ,Map.<String, String>entry("txn_index_changed", "an index of the table was created or dropped after the transaction started; retry the transaction")
        ,Map.<String, String>entry("audit_provider_unsupported", "Unsupported AI provider: %s")
        ,Map.<String, String>entry("audit_provider_error", "AI provider (%s) error: %s")
         ,Map.<String, String>entry("audit_provider_response", "unexpected response from AI provider")
         ,Map.<String, String>entry("control_kind_required", "control command kind is required")
         ,Map.<String, String>entry("control_name_required", "control command name is required")
         ,Map.<String, String>entry("control_auth_salt_hash_required", "salt and hash are required in the control plane")
         ,Map.<String, String>entry("control_passhash_format", "PASSHASH must use the salt:hash format")
         ,Map.<String, String>entry("record_table_required", "record ID table cannot be blank")
         ,Map.<String, String>entry("record_key_required", "record ID key cannot be null")
         ,Map.<String, String>entry("txn_savepoint_name_required", "savepoint name is required")
         ,Map.<String, String>entry("txn_savepoint_not_found", "savepoint does not exist: %s")
         ,Map.<String, String>entry("txn_closed", "transaction is already closed")
         ,Map.<String, String>entry("stmt_join_select", "JOIN is only valid within a SELECT")
         ,Map.<String, String>entry("stmt_jks_server_only", "CREATE JKS is only available on the server")
         ,Map.<String, String>entry("stmt_ns_db_required", "ns and db are required to access the database")
         ,Map.<String, String>entry("stmt_scope_required", "no namespace/database selected")
         ,Map.<String, String>entry("stmt_database_export_missing", "database not found for export: %s/%s")
         ,Map.<String, String>entry("stmt_cluster_backup_invalid", "invalid cluster backup")
         ,Map.<String, String>entry("backup_segment_header_invalid", "the file does not start with a valid v2 backup segment")
         ,Map.<String, String>entry("backup_chain_invalid", "an incremental only restores together with the full backup and the previous incrementals: the first segment must be a full backup")
         ,Map.<String, String>entry("backup_chain_broken", "broken backup chain at segment %d: the incremental starts at version %d, but the previous segment ends at version %d")
         ,Map.<String, String>entry("backup_meta_missing", "segment %d has no !meta line")
         ,Map.<String, String>entry("backup_meta_invalid", "invalid manifest in segment %s")
         ,Map.<String, String>entry("backup_line_invalid", "invalid line in segment %d")
         ,Map.<String, String>entry("backup_truncated", "segment %d truncated: the file ends before the !end line")
         ,Map.<String, String>entry("backup_checksum", "SHA-256 checksum of segment %d does not match: the file was altered or corrupted")
         ,Map.<String, String>entry("backup_counts_mismatch", "counts of segment %d do not match the content")
         ,Map.<String, String>entry("backup_since_ahead", "since (%d) is greater than the engine current version (%d): the lineage changed, take a full backup")
         ,Map.<String, String>entry("physical_unsupported", "physical backup only exists with RocksDB storage")
         ,Map.<String, String>entry("physical_cluster", "in a cluster the physical backup is created on a follower or learner, not on the leader nor during an election")
         ,Map.<String, String>entry("physical_cluster_restore", "physical backup restore and import only apply to a single node")
         ,Map.<String, String>entry("cluster_outcome_unknown", "unknown outcome of the write in group %s: it may have been committed or may still be; check the state before retrying")
         ,Map.<String, String>entry("physical_not_found", "physical backup %d does not exist")
         ,Map.<String, String>entry("physical_busy", "operations in progress did not finish in time: try again shortly")
         ,Map.<String, String>entry("physical_failed", "physical backup failed: %s")
         ,Map.<String, String>entry("physical_source_not_found", "the import source %s does not exist")
         ,Map.<String, String>entry("physical_file_not_found", "physical backup file does not exist: %s")
         ,Map.<String, String>entry("physical_source_required", "writing a file requires the source parameter")
         ,Map.<String, String>entry("pitr_disabled", "the PITR journal is off: enable it with AXON_PITR=on")
         ,Map.<String, String>entry("pitr_invalid_instant", "invalid instant: %s (use ISO 8601, for example 2026-11-26T14:32:10Z)")
         ,Map.<String, String>entry("pitr_segment_not_found", "journal segment does not exist: %s")
         ,Map.<String, String>entry("pitr_no_base_stamp", "physical backup %d has no timestamp; take a new backup")
         ,Map.<String, String>entry("pitr_base_too_new", "physical backup %d already contains writes after %s: pick an older backup")
         ,Map.<String, String>entry("pitr_unreachable", "the journal does not cover the requested instant from backup %d; latest reachable instant: %s")
         ,Map.<String, String>entry("pitr_bad_journal", "unreadable journal: %s")
         ,Map.<String, String>entry("pitr_unavailable", "AXON_PITR was ignored: the PITR journal requires RocksDB storage")
         ,Map.<String, String>entry("txn_active", "there is already an active transaction")
         ,Map.<String, String>entry("kv_scope_key_required", "kv requires ns, db, and key")
         ,Map.<String, String>entry("stmt_live_table_required", "LIVE SELECT requires a source table")
         ,Map.<String, String>entry("stmt_info_scope_unknown", "unknown INFO scope: %s")
         ,Map.<String, String>entry("stmt_info_namespace_required", "INFO FOR NAMESPACE requires a selected namespace")
         ,Map.<String, String>entry("stmt_info_table_required", "INFO FOR TABLE requires a table name")
         ,Map.<String, String>entry("stmt_table_undefined", "table not defined: %s")
         ,Map.<String, String>entry("stmt_saga_record_required", "SAGA through DATABASE LINK requires a record ID")
         ,Map.<String, String>entry("stmt_saga_relate_link_unsupported", "RELATE through DATABASE LINK is not supported inside a SAGA: CANCEL could not undo the edge")
         ,Map.<String, String>entry("stmt_database_link_missing", "database link not found: %s")
         ,Map.<String, String>entry("stmt_field_type_invalid", "invalid type for field '%s': expected %s, received %s")
         ,Map.<String, String>entry("stmt_column_check_other_column", "the CHECK of column '%s' can only refer to that column (it refers to '%s'). To compare columns use a table level CHECK (...) in CREATE TABLE")
         ,Map.<String, String>entry("stmt_add_constraint_unsupported", "ALTER TABLE ... ADD CONSTRAINT is not supported. Declare the CHECK on the column or as CHECK (...) in CREATE TABLE")
         ,Map.<String, String>entry("stmt_foreign_key_unsupported", "table level FOREIGN KEY is not supported. Use REFERENCES on the column itself")
         ,Map.<String, String>entry("stmt_primary_key_nullable", "column '%s' is part of the primary key and cannot accept NULL")
         ,Map.<String, String>entry("stmt_define_field_not_null", "column '%s' is NOT NULL and DEFINE FIELD would remove it. Use ALTER TABLE %s MODIFY COLUMN")
         ,Map.<String, String>entry("stmt_modify_data_mismatch", "cannot alter column '%s': the value in record %s does not fit %s. Change the column to any, convert the data and then change it to the wanted type")
         ,Map.<String, String>entry("stmt_modify_data_missing", "cannot make column '%s' NOT NULL: record %s has no value")
         ,Map.<String, String>entry("stmt_drop_column_indexed", "column '%s' is used by index '%s' (or by partitioning/TTL). Remove it before DROP COLUMN")
         ,Map.<String, String>entry("stmt_insert_rows", "INSERT writes objects. With VALUES, give the column list: INSERT INTO table (a, b) VALUES (1, 2)")
         ,Map.<String, String>entry("stmt_only_many", "ONLY expects at most one record and the statement reached %s")
         ,Map.<String, String>entry("stmt_return_unsupported", "RETURN %s is not supported in %s. Use RETURN AFTER, RETURN NONE or, in UPDATE, UPSERT and DELETE, RETURN BEFORE")
         ,Map.<String, String>entry("stmt_window_invalid", "%s expects a number greater than or equal to zero, received %s")
         ,Map.<String, String>entry("stmt_range_value", "a range (a..b) can only be used with IN, NOT IN or CONTAINS")
         ,Map.<String, String>entry("stmt_variable_undefined", "undefined variable: $%s")
         ,Map.<String, String>entry("stmt_from_function", "FROM only accepts the function type::record(table, key)")
         ,Map.<String, String>entry("stmt_aggregate_in_where", "aggregation is not allowed in WHERE. Use GROUP BY or GROUP ALL with HAVING")
         ,Map.<String, String>entry("stmt_loose_field", "field '%s' is neither aggregated nor in GROUP BY")
         ,Map.<String, String>entry("stmt_having_column", "HAVING can only use aggregates and grouped columns ('%s' is not grouped). To filter records use WHERE")
         ,Map.<String, String>entry("fn_arity", "function %s expects %s argument(s), received %s")
         ,Map.<String, String>entry("fn_argument_type", "function %s expects %s, received %s")
         ,Map.<String, String>entry("stmt_field_type_unknown", "unknown type '%s' for field '%s'. Accepted types: any, string, int, float, number, decimal, bool, datetime, uuid, duration, bytes, array, set, object, record, record<table>, geometry, geometry<shape>, vector, vector<N>")
         ,Map.<String, String>entry("storage_file_corrupted", "unreadable database file: unrecognized format")
         ,Map.<String, String>entry("stmt_drop_column_referenced", "cannot drop column %s: it is used by %s; change that definition first")
         ,Map.<String, String>entry("stmt_assert_failed", "assertion failed for field '%s' with %s")
         ,Map.<String, String>entry("stmt_broken_reference", "broken reference: %s does not exist in %s")
         ,Map.<String, String>entry("stmt_time_travel_invalid", "invalid Time Travel TIMESTAMP: %s")
         ,Map.<String, String>entry("stmt_database_link_error", "database link error: %s")
         ,Map.<String, String>entry("stmt_database_link_namespace", "database link requires a selected namespace")
         ,Map.<String, String>entry("stmt_analyzer_missing", "analyzer not defined: %s")
         ,Map.<String, String>entry("stmt_analyzer_in_use", "analyzer %s is used by index %s of table %s; drop the index first (DROP INDEX %s ON TABLE %s)")
         ,Map.<String, String>entry("stmt_access_needs_ns", "DEFINE ACCESS in NAMESPACE/DATABASE scope requires a selected namespace")
         ,Map.<String, String>entry("stmt_access_needs_db", "DEFINE ACCESS ON DATABASE requires a selected database")
         ,Map.<String, String>entry("stmt_link_needs_ns", "DEFINE DATABASE LINK requires a selected namespace")
         ,Map.<String, String>entry("stmt_link_drop_needs_ns", "DROP DATABASE LINK requires a selected namespace")
         ,Map.<String, String>entry("stmt_saga_missing", "SAGA not found: %s")
         ,Map.<String, String>entry("stmt_saga_inactive", "no active SAGA transaction for correlation: %s")
         ,Map.<String, String>entry("stmt_saga_other_name", "SAGA %s does not match correlation %s, opened by SAGA %s")
         ,Map.<String, String>entry("fn_conversion_invalid", "invalid value for conversion %s: %s")
         ,Map.<String, String>entry("audit_rules_not_stored", "audit %s was restored without rules (stored by an earlier version): drop it and create it again")
         ,Map.<String, String>entry("user_drop_legacy", "a DROP USER for %s was stored by an earlier version; if the user still exists, run DROP USER again")
         ,Map.<String, String>entry("stmt_saga_link_missing", "database link not found for SAGA: %s")
         ,Map.<String, String>entry("stmt_saga_participant_failed", "SAGA participant %s failed during %s: %s")
         ,Map.<String, String>entry("stmt_data_rule_missing", "DATA RULE %s not found")
         ,Map.<String, String>entry("stmt_division_by_zero", "division by zero")
         ,Map.<String, String>entry("arith_operand_type", "operator '%s' requires numbers, but got %s")
         ,Map.<String, String>entry("arith_out_of_range", "result of '%s' is out of numeric range")
         ,Map.<String, String>entry("stmt_function_unknown", "unknown function: %s")
         ,Map.<String, String>entry("stmt_kv_scope_required", "kv:: requires a selected namespace/database")
         ,Map.<String, String>entry("stmt_kv_function_unknown", "unknown kv function: %s")
         ,Map.<String, String>entry("stmt_graph_scope_required", "graph:: requires a selected namespace and database")
         ,Map.<String, String>entry("stmt_graph_record_ids_required", "graph:: requires two record IDs")
         ,Map.<String, String>entry("stmt_graph_function_unknown", "unknown graph function: %s")
         ,Map.<String, String>entry("stmt_identifier_expected", "expected an identifier, found %s")
         ,Map.<String, String>entry("stmt_unique_index_violation", "unique index violation '%s'")
         ,Map.<String, String>entry("stmt_record_id_immutable", "the id of record %s cannot be changed (received %s)")
         ,Map.<String, String>entry("stmt_not_null_violation", "field '%s' of table '%s' cannot be null or absent")
         ,Map.<String, String>entry("stmt_primary_key_violation", "duplicate primary key on table '%s' (%s)")
         ,Map.<String, String>entry("stmt_unique_index_building", "unique index '%s' is still building on this node, retry the write shortly")
         ,Map.<String, String>entry("stmt_table_check_violation", "CHECK of table '%s' rejected the record: %s")
         ,Map.<String, String>entry("stmt_path_unsupported", "unsupported SET path: %s")
         ,Map.<String, String>entry("stmt_path_not_object", "'%s' is not an object: there is no field to write inside it")
         ,Map.<String, String>entry("stmt_path_not_array", "'%s' is not a list: there is no position to write inside it")
         ,Map.<String, String>entry("stmt_path_index", "invalid list position: %s")
         ,Map.<String, String>entry("stmt_patch_invalid", "invalid PATCH operation: %s")
         ,Map.<String, String>entry("stmt_patch_path_missing", "PATCH path does not exist: %s")
         ,Map.<String, String>entry("stmt_patch_test_failed", "PATCH test did not match: %s")
         ,Map.<String, String>entry("stmt_import_too_large", "import refused, nothing was written: %d bytes exceed the transaction limit of %d bytes. Split the file")
         ,Map.<String, String>entry("stmt_import_transaction_control", "import refused, nothing was written: the file cannot contain %s, because it already runs in a single transaction")
         ,Map.<String, String>entry("stmt_record_exists", "record %s already exists; use UPDATE or UPSERT to change it")
         ,Map.<String, String>entry("stmt_export_edge_unreadable", "the export cannot represent the edge '%s'")
         ,Map.<String, String>entry("stmt_hash_algorithm_unavailable", "hash algorithm unavailable: %s")
         ,Map.<String, String>entry("fn_timezone_invalid", "invalid time zone: %s (for example America/Sao_Paulo or UTC)")
         ,Map.<String, String>entry("fn_duration_invalid", "invalid duration: %s (for example 30s, 10m, 1h or 1d)")
         ,Map.<String, String>entry("parser_having_requires_group", "HAVING requires GROUP BY or GROUP ALL")
         ,Map.<String, String>entry("stmt_unrelate_link_unsupported", "UNRELATE does not support DATABASE LINK yet")
         ,Map.<String, String>entry("stmt_relate_separator", "RELATE does not accept | in the edge type, table or id: %s")
,Map.<String, String>entry("embedding_missing", "embedding is not defined: %s")
,Map.<String, String>entry("embedding_in_use", "embedding %s is used by field %s.%s; drop or change the field first")
,Map.<String, String>entry("embedding_key_missing", "environment variable %s (key of embedding %s) is not set on the server")
,Map.<String, String>entry("embedding_host_not_allowed", "host %s is not allowed for embeddings (AXON_EMBEDDING_ALLOWED_HOSTS)")
,Map.<String, String>entry("embedding_key_env_not_allowed", "environment variable %s cannot be an embedding key (AXON_ names are reserved and AXON_EMBEDDING_ALLOWED_ENV, when set, lists the allowed ones)")
,Map.<String, String>entry("embedding_read_argument", "read-only session: the embedding text must be written in the query or come from a variable, never from a record")
,Map.<String, String>entry("embedding_read_too_many", "read-only session: each request sends at most %s different texts to the embedding provider")
,Map.<String, String>entry("embedding_read_too_long", "read-only session: the embedding text is longer than %s characters")
,Map.<String, String>entry("session_read_only_link", "read-only session: DATABASE LINK refused")
,Map.<String, String>entry("audit_unplaced_case", "case %s was stored without its database of origin and can only be denied; send the statement again")
,Map.<String, String>entry("session_read_only_server_wide", "read-only session: this query covers the whole server and requires an identity with ROOT scope")
,Map.<String, String>entry("embedding_read_busy", "read-only session: the embedding provider query slots are busy, try again")
,Map.<String, String>entry("info_root_scope", "INFO FOR ROOT requires an identity with ROOT scope")
,Map.<String, String>entry("embedding_url_invalid", "invalid embedding URL: %s (use http:// or https://)")
,Map.<String, String>entry("embedding_http_error", "the embedding provider answered %s: %s")
,Map.<String, String>entry("embedding_unreachable", "embedding provider unreachable (%s): %s")
,Map.<String, String>entry("embedding_bad_response", "invalid response from the embedding provider: %s")
,Map.<String, String>entry("embedding_dimension_mismatch", "embedding %s returned a vector of dimension %s, but it was declared with %s")
,Map.<String, String>entry("embedding_field_type", "field %s with EMBEDDING needs type vector<%s> (embedding dimension %s)")
,Map.<String, String>entry("embedding_source_not_text", "the source field %s of the embedding must be text")
,Map.<String, String>entry("embedding_index_dimension", "index %s has dimension %s, but field %s follows embedding %s of dimension %s")
,Map.<String, String>entry("embedding_input_required", "vector::embed requires a text")
,Map.<String, String>entry("embedding_field_unknown", "field %s of table %s does not follow any embedding")
,Map.<String, String>entry("embedding_provider_unsupported", "unsupported embedding provider: %s (use http)")
         ,Map.<String, String>entry("rpc_parameters_required", "missing parameters for %s")
         ,Map.<String, String>entry("rpc_kv_set_value_required", "kv_set requires value (ns, db, key, value)")
         ,Map.<String, String>entry("rpc_parameter_string", "parameter %d of %s must be a string")
         ,Map.<String, String>entry("rpc_select_parameters_required", "missing parameters for select (what, where?)")
         ,Map.<String, String>entry("rpc_select_empty", "select received an empty query")
         ,Map.<String, String>entry("rpc_data_method_unsupported", "unsupported data method: %s")
         ,Map.<String, String>entry("rpc_identifier_string", "identifier must be a string")
         ,Map.<String, String>entry("rpc_identifier_invalid", "invalid identifier: %s")
         ,Map.<String, String>entry("rpc_data_object", "data must be an object")
         ,Map.<String, String>entry("rpc_invalid_parameters", "invalid parameters: %s")
         ,Map.<String, String>entry("rpc_parse_error", "parse error: %s")
         ,Map.<String, String>entry("rpc_request_invalid", "Invalid RPC request")
         ,Map.<String, String>entry("rpc_scope_forbidden", "token lacks permission for the selected namespace/database")
         ,Map.<String, String>entry("rpc_query_parameters_required", "missing parameters for query")
         ,Map.<String, String>entry("rpc_cert_handshake_unavailable", "certificate handshake unavailable: server authentication is disabled")
         ,Map.<String, String>entry("rpc_truststore_unregistered", "JKS truststore not registered: %s")
         ,Map.<String, String>entry("rpc_live_parameters_required", "missing parameters for live (table)")
         ,Map.<String, String>entry("rpc_kill_parameters_required", "missing parameters for kill (live query id)")
         ,Map.<String, String>entry("rpc_key_value_parameters_required", "missing parameters for %s (key, value)")
         ,Map.<String, String>entry("rpc_unset_parameters_required", "missing parameters for unset (key)")
         ,Map.<String, String>entry("rpc_signup_unavailable", "signup unavailable: server authentication is disabled")
         ,Map.<String, String>entry("rpc_signup_invalid", "invalid signup credentials")
         ,Map.<String, String>entry("rpc_signup_user_invalid", "invalid signup credentials (user)")
         ,Map.<String, String>entry("rpc_signup_scope_required", "signup requires scope (ns/db)")
         ,Map.<String, String>entry("rpc_method_unsupported", "unsupported method: %s")
         ,Map.<String, String>entry("rpc_certificate_begin_parameters", "missing parameters for certificate.begin (store)")
         ,Map.<String, String>entry("rpc_certificate_store_required", "certificate store is required")
         ,Map.<String, String>entry("rpc_certificate_complete_parameters", "missing parameters for certificate.complete")
         ,Map.<String, String>entry("rpc_certificate_user_required", "user must be an explicit CPF or CNPJ")
         ,Map.<String, String>entry("rpc_certificate_chain_required", "base64 DER chain is required")
         ,Map.<String, String>entry("rpc_certificate_chain_invalid", "invalid base64 DER chain")
         ,Map.<String, String>entry("rpc_certificate_field_required", "%s is required in certificate.complete")
         ,Map.<String, String>entry("http_cluster_unconfigured", "cluster is not configured")
         ,Map.<String, String>entry("http_cluster_leader_required", "only a leader can manage members")
         ,Map.<String, String>entry("http_body_address_required", "body requires \"address\": \"<host:port>\"")
         ,Map.<String, String>entry("http_json_invalid", "invalid JSON")
         ,Map.<String, String>entry("http_body_object_required", "body must be a JSON object")
         ,Map.<String, String>entry("http_truststore_fields_required", "name, path, and password are required")
         ,Map.<String, String>entry("http_shard_leader_required", "only the leader can move shards")
         ,Map.<String, String>entry("http_shard_fields_required", "body requires \"ns\", \"db\", and \"to\"")
         ,Map.<String, String>entry("query_timeout", "query timeout exceeded")
         ,Map.<String, String>entry("query_timeout_partial", "query timeout exceeded: part of the script had already been applied; the remaining statements did not run")
         ,Map.<String, String>entry("txn_doomed_by_timeout", "transaction rolled back: one of its statements exceeded the query timeout")
         ,Map.<String, String>entry("query_cancelled", "query cancelled")
         ,Map.<String, String>entry("txn_external_not_retried", "the write was not committed, but the statement already called an external service: check before retrying (%s)")
         ,Map.<String, String>entry("qos_queue_full", "analytical query rejected: the queue is full")
         ,Map.<String, String>entry("qos_queue_timeout", "analytical query rejected: no slot within %s ms")
         ,Map.<String, String>entry("qos_budget", "analytical query exceeded the %s ms time limit")
         ,Map.<String, String>entry("admin_activity_not_found", "query, session or transaction not found (it may have already finished)")
         ,Map.<String, String>entry("admin_activity_self", "you cannot end your own session")
         ,Map.<String, String>entry("admin_activity_root", "root sessions cannot be ended here")
         ,Map.<String, String>entry("admin_activity_busy", "the session is running a statement; cancel it first")
         ,Map.<String, String>entry("rpc_internal_error", "internal error: %s")
         ,Map.<String, String>entry("http_auth_success", "Authentication succeeded")
         ,Map.<String, String>entry("mcp_body_invalid", "invalid body")
         ,Map.<String, String>entry("mcp_method_required", "method is required")
         ,Map.<String, String>entry("mcp_parameters_invalid", "invalid params")
         ,Map.<String, String>entry("mcp_name_required", "name is required")
         ,Map.<String, String>entry("mcp_session_not_found", "MCP session not found")
         ,Map.<String, String>entry("mcp_tool_not_found", "tool not found: %s")
         ,Map.<String, String>entry("graphql_query_empty", "empty query")
         ,Map.<String, String>entry("rate_limit_exceeded", "request rate limit exceeded")
         ,Map.<String, String>entry("cert_challenge_invalid", "invalid or expired certificate challenge")
         ,Map.<String, String>entry("cert_chain_missing", "certificate chain is missing")
         ,Map.<String, String>entry("cert_x509_invalid", "invalid X.509 certificate")
         ,Map.<String, String>entry("cert_trust_anchors_missing", "JKS has no trusted certificate authorities")
         ,Map.<String, String>entry("cert_chain_rejected", "certificate chain rejected")
         ,Map.<String, String>entry("cert_revoked", "certificate has been revoked")
         ,Map.<String, String>entry("cert_revocation_unavailable", "certificate revocation status could not be verified")
         ,Map.<String, String>entry("cert_algorithm_unsupported", "unsupported certificate algorithm")
         ,Map.<String, String>entry("cert_signature_invalid", "invalid certificate signature")
         ,Map.<String, String>entry("cert_signature_verify_failed", "could not verify certificate signature")
         ,Map.<String, String>entry("auth_signup_user_invalid", "invalid user for signup")
         ,Map.<String, String>entry("auth_signup_user_exists", "the user already exists in this database; signup does not change an existing user")
         ,Map.<String, String>entry("cert_store_name_path_required", "JKS name and path are required")
         ,Map.<String, String>entry("cert_store_password_required", "JKS password is required")
         ,Map.<String, String>entry("cert_store_load_failed", "could not load JKS %s")
         ,Map.<String, String>entry("jks_reload_failed", "truststore %s could not be reloaded at startup: %s")
         ,Map.<String, String>entry("geo_h3_unavailable", "H3 native library unavailable: %s")
         ,Map.<String, String>entry("geo_h3_too_many_cells", "%s would produce too many cells (limit %s)")
        ,Map.<String, String>entry("value_string_null", "string value cannot be null")
        ,Map.<String, String>entry("value_uuid_null", "UUID value cannot be null")
        ,Map.<String, String>entry("value_datetime_null", "datetime value cannot be null")
        ,Map.<String, String>entry("value_type_mismatch", "expected %s but was %s")
        ,Map.<String, String>entry("value_record_table_blank", "record ID table cannot be blank")
        ,Map.<String, String>entry("value_record_key_null", "record ID key cannot be null")
        ,Map.<String, String>entry("value_duration_empty", "duration is empty")
        ,Map.<String, String>entry("value_duration_unexpected_syntax", "unexpected syntax in '%s'")
        ,Map.<String, String>entry("value_duration_invalid", "invalid duration: '%s'")
        ,Map.<String, String>entry("json_parse_error", "JSON error: %s")
        ,Map.<String, String>entry("json_extra_content", "extra content after JSON value")
        ,Map.<String, String>entry("json_unexpected_end", "unexpected end of input")
        ,Map.<String, String>entry("json_expected_object_key", "expected string as object key")
        ,Map.<String, String>entry("json_expected_object_separator", "expected ',' or '}' in object")
        ,Map.<String, String>entry("json_invalid_decimal", "invalid decimal")
        ,Map.<String, String>entry("json_invalid_base64", "invalid Base64 bytes")
        ,Map.<String, String>entry("json_invalid_datetime", "invalid datetime")
        ,Map.<String, String>entry("json_invalid_uuid", "invalid UUID")
        ,Map.<String, String>entry("json_invalid_record", "invalid record: %s")
        ,Map.<String, String>entry("json_expected_array_separator", "expected ',' or ']' in array")
        ,Map.<String, String>entry("json_invalid_number", "invalid JSON number: %s")
        ,Map.<String, String>entry("json_invalid_number_empty", "invalid JSON number")
        ,Map.<String, String>entry("json_truncated_unicode_escape", "truncated Unicode escape")
        ,Map.<String, String>entry("json_invalid_unicode_escape", "invalid Unicode escape")
        ,Map.<String, String>entry("json_invalid_escape", "invalid JSON escape: \\%s")
        ,Map.<String, String>entry("json_unterminated_string", "unterminated JSON string")
        ,Map.<String, String>entry("json_invalid_literal", "invalid JSON literal")
        ,Map.<String, String>entry("json_expected_character", "expected '%s' but was '%s'")
        ,Map.<String, String>entry("lexer_unterminated_block_comment", "unterminated block comment")
        ,Map.<String, String>entry("lexer_unterminated_string", "unterminated string")
        ,Map.<String, String>entry("lexer_unterminated_identifier", "unterminated identifier")
        ,Map.<String, String>entry("lexer_unnamed_parameter", "unnamed parameter")
        ,Map.<String, String>entry("lexer_unknown_duration_unit", "unknown duration unit: %s")
        ,Map.<String, String>entry("lexer_unexpected_character", "unexpected character '%s'")
        ,Map.<String, String>entry("lexer_parse_error", "lexical analysis error at position %d: %s")
        ,Map.<String, String>entry("parser_expected_token", "expected %s at position %d but found '%s'")
        ,Map.<String, String>entry("parser_expected_keyword", "expected keyword '%s' at position %d")
        ,Map.<String, String>entry("parser_unexpected_statement", "unexpected statement at position %d: '%s'")
        ,Map.<String, String>entry("parser_unexpected_describe", "unexpected DESCRIBE at position %d: '%s'")
        ,Map.<String, String>entry("parser_unexpected_remove", "unexpected REMOVE at position %d: '%s'")
        ,Map.<String, String>entry("parser_show_data_expected_rules", "SHOW DATA expected RULES at position %d")
        ,Map.<String, String>entry("parser_unexpected_show", "unexpected SHOW at position %d: '%s'")
        ,Map.<String, String>entry("parser_expected_word", "expected word '%s' at position %d")
        ,Map.<String, String>entry("parser_create_data_expected_rule", "CREATE DATA expected RULE at position %d")
        ,Map.<String, String>entry("parser_select_expected_from", "SELECT expected FROM")
        ,Map.<String, String>entry("parser_join_expected_condition", "JOIN ON expected '<field> = <field>'")
        ,Map.<String, String>entry("parser_time_travel_expected_selector", "AT/BEFORE requires TIMESTAMP, COMMIT, or STATEMENT at position %d")
        ,Map.<String, String>entry("parser_live_expected_select", "LIVE SELECT expected a SELECT")
        ,Map.<String, String>entry("parser_explain_expected_select", "EXPLAIN expected a SELECT")
        ,Map.<String, String>entry("parser_unknown_permission_action", "unknown permission action: %s")
        ,Map.<String, String>entry("parser_define_user_expected_credential", "DEFINE USER requires PASSWORD, PASSHASH, or CERTIFICATE")
        ,Map.<String, String>entry("parser_unexpected_define", "unexpected DEFINE at position %d: '%s'")
        ,Map.<String, String>entry("parser_drop_data_expected_rule", "DROP DATA expected RULE at position %d")
        ,Map.<String, String>entry("parser_unexpected_drop", "unexpected DROP at position %d: '%s'")
         ,Map.<String, String>entry("parser_delete_table", "DELETE TABLE does not exist: use DROP TABLE %s to remove the table, or DELETE %s to delete its records")
        ,Map.<String, String>entry("parser_invalid_auth_target", "DEFINE USER/ACCESS requires ON ROOT, ON NAMESPACE, or ON DATABASE")
        ,Map.<String, String>entry("parser_invalid_info", "invalid INFO at position %d")
        ,Map.<String, String>entry("parser_invalid_audit_case_status", "SET AUDIT CASE expects AUTHORIZED or DENIED but found '%s'")
        ,Map.<String, String>entry("parser_invalid_record_key", "invalid record key at position %d: '%s'")
        ,Map.<String, String>entry("parser_unexpected_expression", "unexpected expression at position %d: '%s'")
        ,Map.<String, String>entry("parser_invalid_literal", "invalid literal at position %d")
        ,Map.<String, String>entry("parser_join_outside_select", "JOIN is only valid within a SELECT")
,Map.<String, String>entry("parser_define_user_credential_count", "DEFINE USER requires exactly one of PASSWORD, PASSHASH, or CERTIFICATE")
          ,Map.<String, String>entry("parser_fingerprint_requires_certificate", "FINGERPRINT requires CERTIFICATE")
          ,Map.<String, String>entry("parser_unexpected_alter", "unexpected ALTER at position %d: '%s'")
          ,Map.<String, String>entry("parser_alter_table_no_ops", "ALTER TABLE requires at least one operation (ADD, DROP, MODIFY COLUMN)")
          ,Map.<String, String>entry("parser_unexpected_create", "unexpected CREATE at position %d: '%s'")
          ,Map.<String, String>entry("stmt_field_missing", "field '%s' not found in table '%s'")
          ,Map.<String, String>entry("stmt_index_missing", "index '%s' not found")
          ,Map.<String, String>entry("stmt_index_missing_on_table", "index %s not defined on table %s")
          ,Map.<String, String>entry("stmt_event_missing", "event '%s' not found")
          ,Map.<String, String>entry("live_needs_channel", "LIVE SELECT needs a channel for notifications: use the WebSocket (/rpc/ws)")
          ,Map.<String, String>entry("stmt_fetch_unknown", "FETCH %s: the query has no such column")
          ,Map.<String, String>entry("stmt_graph_direction", "invalid direction: '%s' (use out, in or both)")
          ,Map.<String, String>entry("parser_no_timeout", "there is no TIMEOUT clause")
          ,Map.<String, String>entry("stmt_event_exists", "event %s already exists on table %s with another definition; use DROP EVENT first")
          ,Map.<String, String>entry("stmt_index_exists", "index %s already exists on table %s with another definition; use DROP INDEX first")
          ,Map.<String, String>entry("stmt_index_no_column", "index %s: column %s does not exist in table %s")
          ,Map.<String, String>entry("stmt_index_no_table", "index %s: table %s does not exist")
          ,Map.<String, String>entry("stmt_drop_ambiguous", "more than one %s is named %s; name the table with ON TABLE")
          ,Map.<String, String>entry("stmt_join_column", "in a query with JOIN write table.column: '%s' does not name a table")
          ,Map.<String, String>entry("stmt_join_alias", "%s appears more than once in the JOIN; give each a distinct apelido (alias)")
          ,Map.<String, String>entry("stmt_join_on", "the JOIN ON condition must be table.column = joinedTable.column")
          ,Map.<String, String>entry("stmt_join_kind", "%s JOIN is not supported; use JOIN or LEFT JOIN")
          ,Map.<String, String>entry("stmt_join_fetch", "FETCH is not accepted in a query with JOIN")
          ,Map.<String, String>entry("stmt_no_history", "historical query (AT or BEFORE) unavailable: Time Travel is off in this database. Turn it on with ALTER DATABASE SET TIME TRAVEL true")
          ,Map.<String, String>entry("stmt_tt_unsupported_storage", "this storage does not keep version history; Time Travel needs the disk storage (RocksDB) or the in-memory one")
          ,Map.<String, String>entry("stmt_tt_before_since", "this database's history only holds from %s on; the requested instant is earlier")
          ,Map.<String, String>entry("stmt_tt_future", "the requested instant (%s) is in the future")
          ,Map.<String, String>entry("stmt_tt_selector", "AT/BEFORE with %s is not supported yet; use TIMESTAMP")
          ,Map.<String, String>entry("stmt_tt_partitioned", "Time Travel does not work on a partitioned table yet")
          ,Map.<String, String>entry("stmt_tt_unsupported_here", "AT and BEFORE do not work in %s")
          ,Map.<String, String>entry("stmt_tt_retention", "invalid RETENTION: give a positive duration, for example 7d or 12h")
          ,Map.<String, String>entry("parser_time_travel_flag", "SET TIME TRAVEL expects true or false")
         ,Map.<String, String>entry("backup_s3_uri_required", "URI must start with s3://")
         ,Map.<String, String>entry("backup_s3_upload_failed", "S3 upload error: %s")
         ,Map.<String, String>entry("backup_s3_upload_stream_failed", "S3 stream upload error: %s")
         ,Map.<String, String>entry("backup_s3_download_failed", "S3 download error: %s")
         ,Map.<String, String>entry("backup_s3_list_failed", "S3 listObjects error: %s")
         ,Map.<String, String>entry("backup_s3_delete_failed", "S3 deleteObject error: %s")
         ,Map.<String, String>entry("backup_s3_connection_failed", "S3 connection error opening %s: %s")
         ,Map.<String, String>entry("backup_s3_signature_failed", "AWS V4 signing error: %s")
         ,Map.<String, String>entry("backup_s3_operation_failed", "S3 %s error: %d %s")
         ,Map.<String, String>entry("backup_encrypt_failed", "backup encryption failed: %s")
         ,Map.<String, String>entry("backup_encryption_key_required", "encrypted backup requires AXON_S3_ENCRYPT_KEY")
         ,Map.<String, String>entry("backup_encrypted_payload_missing", "encrypted backup has no payload")
         ,Map.<String, String>entry("backup_encrypted_nonce_missing", "encrypted backup is corrupt (missing nonce)")
         ,Map.<String, String>entry("backup_decrypt_failed", "backup decryption failed: %s")
         ,Map.<String, String>entry("crypto_sha256_unavailable", "SHA-256 unavailable")
         ,Map.<String, String>entry("crypto_hmac_sha256_unavailable", "HmacSHA256 unavailable")
         ,Map.<String, String>entry("database_link_query_failed", "database link query failed: HTTP %d %s")
         ,Map.<String, String>entry("database_link_unknown_error", "unknown error")
         ,Map.<String, String>entry("database_link_remote_error", "database link remote error: %s")
         ,Map.<String, String>entry("database_link_connection_failed", "database link connection failed: %s")
         ,Map.<String, String>entry("saga_compensation_link_missing", "database link not found for compensation: %s")
         ,Map.<String, String>entry("saga_compensation_refused", "saga step cannot be compensated safely: %s")
         ,Map.<String, String>entry("saga_compensation_only", "a saga compensation session only runs its own compensation")
         ,Map.<String, String>entry("saga_scope_refused", "the token scope does not reach the saga %s")
         ,Map.<String, String>entry("saga_compensation_not_applied", "participant %s did not remove the record: compensation is still pending")
         ,Map.<String, String>entry("storage_version_conflict", "version conflict on key '%s'")
         ,Map.<String, String>entry("write_wait_expired", "another write held this data for more than %s seconds: run the command again")
         ,Map.<String, String>entry("storage_phantom_read", "phantom read in prefix '%s': '%s'")
         ,Map.<String, String>entry("rocksdb_open_failed", "failed to open RocksDB at %s")
         ,Map.<String, String>entry("rocksdb_column_family_missing", "column family '%s' not found in existing database")
         ,Map.<String, String>entry("cluster_node_id_required", "node_id and cluster_id are required")
         ,Map.<String, String>entry("cluster_address_invalid", "invalid address: %s")
         ,Map.<String, String>entry("cluster_database_group_missing", "database has no group: %s/%s")
         ,Map.<String, String>entry("cluster_local_member_missing", "local member is missing")
         ,Map.<String, String>entry("cluster_members_required", "group requires members")
         ,Map.<String, String>entry("cluster_node_unknown", "unknown node %s")
         ,Map.<String, String>entry("cluster_group_required", "at least one group is required")
         ,Map.<String, String>entry("cluster_raft_payload_invalid", "invalid Raft payload")
         ,Map.<String, String>entry("cluster_raft_append_legacy", "legacy Append payload")
         ,Map.<String, String>entry("cluster_raft_append_invalid", "invalid Raft append")
         ,Map.<String, String>entry("cluster_raft_listener_failed", "Raft listener failed")
         ,Map.<String, String>entry("jwt_sign_failed", "JWT signing failed")
         ,Map.<String, String>entry("cert_x509_unavailable", "X.509 unavailable")
          ,Map.<String, String>entry("cert_fingerprint_failed", "could not calculate fingerprint")
          ,Map.<String, String>entry("jdbc_connection_failed", "failed to connect: %s")
          ,Map.<String, String>entry("jdbc_prepare_call_unsupported", "prepareCall is not supported")
          ,Map.<String, String>entry("jdbc_connection_closed", "connection is closed or WebSocket is disconnected")
          ,Map.<String, String>entry("jdbc_execute_failed", "failed to execute: %s")
          ,Map.<String, String>entry("jdbc_unwrap_unsupported", "unwrap not supported for %s")
          ,Map.<String, String>entry("jdbc_join_saga_failed", "failed to join saga %s: %s")
          ,Map.<String, String>entry("jdbc_leave_saga_failed", "failed to leave saga")
,Map.<String, String>entry("jdbc_driver_registration_failed", "failed to register AxonBase JDBC driver")
          ,Map.<String, String>entry("jdbc_invalid_identifier", "invalid SQL identifier: %s")
          ,Map.<String, String>entry("jdbc_statement_closed", "statement is closed")
          ,Map.<String, String>entry("jdbc_param_not_set", "parameter %d not set")
          ,Map.<String, String>entry("jdbc_batch_failed", "batch command %d failed: %s")
          ,Map.<String, String>entry("jdbc_batch_query_refused", "a query that returns rows is not allowed in a batch")
          ,Map.<String, String>entry("jdbc_batch_sql_on_prepared", "addBatch(String) is not valid on a PreparedStatement; set the parameters and call addBatch()")
          ,Map.<String, String>entry("jdbc_feature_unsupported", "feature not supported by the AxonBase JDBC driver: %s")
          ,Map.<String, String>entry("jdbc_param_invalid_index", "invalid parameter index: %d")
          ,Map.<String, String>entry("jdbc_parent_logger_unsupported", "getParentLogger is not supported")
          ,Map.<String, String>entry("sdk_connect_failed", "failed to connect to %s: %s: %s")
          ,Map.<String, String>entry("sdk_certificate_begin_response_invalid", "invalid certificate.begin response")
          ,Map.<String, String>entry("sdk_certificate_complete_response_invalid", "invalid certificate.complete response")
          ,Map.<String, String>entry("sdk_websocket_closed", "WebSocket connection is not open")
          ,Map.<String, String>entry("sdk_send_failed", "failed to send %s")
          ,Map.<String, String>entry("sdk_call_timeout", "call timed out: %s")
          ,Map.<String, String>entry("sdk_call_interrupted", "call interrupted")
          ,Map.<String, String>entry("sdk_call_execution_failed", "call execution failed: %s")
          ,Map.<String, String>entry("sdk_rpc_response_invalid", "RPC response is not an object")
          ,Map.<String, String>entry("sdk_server_error", "server error: %s")
          ,Map.<String, String>entry("sdk_saga_already_begun", "SAGA already begun: %s")
          ,Map.<String, String>entry("sdk_saga_begin_failed", "failed to begin SAGA: %s")
          ,Map.<String, String>entry("sdk_saga_not_begun", "SAGA not begun")
          ,Map.<String, String>entry("sdk_saga_already_finished", "SAGA already finished")
          ,Map.<String, String>entry("sdk_saga_commit_failed", "SAGA commit failed: %s")
          ,Map.<String, String>entry("sdk_transaction_already_begun", "transaction already begun: %s")
          ,Map.<String, String>entry("sdk_transaction_not_begun", "transaction not begun")
          ,Map.<String, String>entry("sdk_transaction_already_finished", "transaction already finished")
          ,Map.<String, String>entry("sdk_axon_required", "axon must not be null")
          ,Map.<String, String>entry("sdk_correlation_id_required", "correlationId must not be null")
          ,Map.<String, String>entry("sdk_migration_directory_not_found", "migration directory not found: %s")
          ,Map.<String, String>entry("sdk_migration_read_failed", "failed to read migration: %s")
          ,Map.<String, String>entry("sdk_migration_checksum_changed", "migration checksum changed: %s")
          ,Map.<String, String>entry("sdk_migration_duplicate_version", "duplicate migration version: %s")
          ,Map.<String, String>entry("spring_saga_scope_required", "sagaScope must not be null")
          ,Map.<String, String>entry("spring_transaction_manager_required", "transactionManager must not be null")
          ,Map.<String, String>entry("spring_work_required", "work must not be null")
          ,Map.<String, String>entry("spring_saga_name_required", "sagaName must not be blank")
          ,Map.<String, String>entry("spring_correlation_id_blank", "correlationId must not be blank")
          ,Map.<String, String>entry("spring_no_active_saga", "no active SAGA for correlation: %s")
          ,Map.<String, String>entry("spring_datasource_required", "dataSource must not be null")
          ,Map.<String, String>entry("spring_join_saga_failed", "failed to join saga for correlation: %s")
          ,Map.<String, String>entry("spring_ws_insecure_url", "insecure URL: use wss:// for authenticated connections")

    );

    static {
        BUNDLES.put("pt-BR", PartitionMessages.addTo(PT_BR, PartitionMessages.PT_BR));
        BUNDLES.put("en", PartitionMessages.addTo(EN, PartitionMessages.EN));
    }

    private static volatile String currentLang = "pt-BR";

    private Messages() {}

    /** Set the current language (e.g., "pt-BR", "en"). */
    public static void setLanguage(String lang) {
        if (lang == null || lang.isBlank()) return;
        String normalized = lang.equals("en") || lang.equals("en-US") || lang.equals("en-GB") ? "en" : "pt-BR";
        currentLang = normalized;
    }

    /** Get the current language code. */
    public static String language() { return currentLang; }

    /** Escolhe o texto no idioma atual, para mensagens escritas junto do código que as lança. */
    public static String pick(String ptBr, String en) {
        return "en".equals(currentLang) ? en : ptBr;
    }

    /** Get a formatted message for the current language. */
    public static String get(String key, Object... args) {
        Map<String, String> bundle = BUNDLES.get(currentLang);
        if (bundle == null) bundle = PT_BR;
        String msg = bundle.get(key);
        if (msg == null) return key;
        return args.length > 0 ? String.format(msg, args) : msg;
    }

    /** Get a message for a specific language without changing the global setting. */
    public static String getForLanguage(String lang, String key, Object... args) {
        Map<String, String> bundle = BUNDLES.get(lang.equals("en") ? "en" : "pt-BR");
        if (bundle == null) bundle = PT_BR;
        String msg = bundle.get(key);
        if (msg == null) return key;
        return args.length > 0 ? String.format(msg, args) : msg;
    }
}
