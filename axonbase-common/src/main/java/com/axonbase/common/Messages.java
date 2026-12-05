package com.axonbase.common;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Internationalization (i18n) message bundle for AxonBase.
 * Supports pt-BR (default) and en. Configured via {@code lang} in axonbase.conf.
 */
public final class Messages {

    private static final Map<String, Map<String, String>> BUNDLES = new ConcurrentHashMap<>();

    private static final Map<String, String> PT_BR = Map.ofEntries(
        Map.entry("cert_login_title", "Login por Certificado Digital"),
        Map.entry("cert_login_heading", "Login por Certificado Digital"),
        Map.entry("cert_login_eyebrow", "AxonBase Secure Access"),
        Map.entry("cert_login_subtitle", "Certificado validado. Use esta credencial temporária para iniciar uma sessão segura."),
        Map.entry("cert_credential_ready", "Credencial pronta"),
        Map.entry("cert_credential_unavailable", "Credencial indisponível"),
        Map.entry("cert_verified", "Verificado"),
        Map.entry("cert_expires_template", "Expira em __SECONDS__ segundos"),
        Map.entry("cert_connection", "Conexão JDBC"),
        Map.entry("cert_copy_user", "Copiar Usuário"),
        Map.entry("cert_copy_password", "Copiar Senha"),
        Map.entry("cert_copied", "Copiado!"),
        Map.entry("cert_user_label", "Usuário (CPF/CNPJ)"),
        Map.entry("cert_password_label", "Senha Temporária"),
        Map.entry("cert_expires", "Expira em %d segundos"),
        Map.entry("cert_instructions", "Instruções para DataGrip / JDBC"),
        Map.entry("cert_url_label", "URL"),
        Map.entry("cert_user_field", "Usuário"),
        Map.entry("cert_password_field", "Senha"),
        Map.entry("cert_ns_db", "Namespace e Database: escolha o escopo onde o usuário está registrado."),
        Map.entry("cert_no_chain", "Este endpoint requer um certificado digital via TLS mútuo (mTLS).<br><br>Configure o servidor com <code>AXON_TLS_CERT</code>, <code>AXON_TLS_KEY</code> e <code>AXON_TLS_CA</code> apontando para o truststore JKS.<br><br>Alternativamente, use o cliente RPC com:<br><code>certificate.begin</code> e <code>certificate.complete</code>"),
        Map.entry("cert_no_user", "Certificado validado, mas não foi possível extrair CPF/CNPJ automaticamente."),
        Map.entry("cert_invalid_cpf", "CPF/CNPJ inválido: %s"),
        Map.entry("cert_confirm", "Confirmar"),
        Map.entry("cert_type_cpf", "Digite o CPF ou CNPJ:"),
        Map.entry("cert_error", "Erro: %s"),
        Map.entry("cert_store_not_found", "Truststore JKS <strong>%s</strong> não encontrado. Registre-o via POST /admin/truststores."),
        Map.entry("auth_invalid", "credenciais inválidas"),
        Map.entry("auth_required", "usuário não autenticado"),
        Map.entry("auth_forbidden", "administração exige autenticação ROOT"),
        Map.entry("auth_role_required", "operação exige o papel %s"),
        Map.entry("session_read_only", "sessão somente leitura: escrita recusada"),
        Map.entry("admin_restore_line_too_long", "linha do backup maior que %s bytes"),
        Map.entry("admin_restore_body_too_large", "corpo do backup excede o limite aceito"),
        Map.entry("http_role_cap_invalid", "Axon-Role-Cap inválido: %s (use viewer ou operator)"),
        Map.entry("admin_invalid_backup_type", "tipo de backup inválido: use auto ou full"),
        Map.entry("admin_backup_unconfigured", "backup S3 não está configurado"),
        Map.entry("admin_backup_running", "já existe um backup em andamento"),
        Map.entry("admin_restore_confirm", "confirme a restauração com confirm=true"),
        Map.entry("admin_restore_cluster", "restauração por esta API não é suportada em cluster"),
        Map.entry("admin_restore_not_empty", "o armazenamento tem dados; use force=true para sobrescrever"),
        Map.entry("admin_restore_failed", "a restauração falhou"),
        Map.entry("admin_internal_error", "erro interno"),
        Map.entry("admin_invalid_name", "nome inválido: use letras, números e sublinhado, começando por letra"),
        Map.entry("admin_invalid_scope", "escopo inválido: use ROOT, NAMESPACE ou DATABASE"),
        Map.entry("admin_invalid_role", "papel inválido"),
        Map.entry("admin_scope_params_required", "informe ns e db conforme o escopo"),
        Map.entry("admin_invalid_expiry", "expiresInDays deve estar entre 1 e 3650"),
        Map.entry("admin_invalid_status", "status inválido"),
        Map.entry("admin_invalid_decision", "decisão inválida: use AUTHORIZED ou DENIED"),
        Map.entry("admin_invalid_from", "parâmetro from inválido: use RFC 3339 ou epoch em milissegundos"),
        Map.entry("admin_multipart_required", "envie multipart/form-data com name, password e file"),
        Map.entry("admin_invalid_days", "days deve ser um inteiro"),
        Map.entry("admin_invalid_field", "campo inválido: %s"),
        Map.entry("admin_param_required", "parâmetro obrigatório: %s"),
        Map.entry("admin_invalid_limit", "limit deve ser um inteiro positivo"),
        Map.entry("admin_invalid_since", "since deve ser um instante RFC 3339"),
        Map.entry("backup_stream_truncated", "backup criptografado truncado ou vazio"),
        Map.entry("admin_invalid_export_type", "tipo de exportação inválido: use full ou incremental"),
        Map.entry("admin_invalid_since_version", "since deve ser a versão (inteiro positivo) devolvida em X-Axon-Backup-Version"),
        Map.entry("admin_backup_stream_invalid", "o corpo não é um backup .axbak válido: %s"),
        Map.entry("admin_field_required", "campo obrigatório: %s"),
        Map.entry("admin_not_found", "recurso não encontrado"),
        Map.entry("audit_self_decision", "usuário bloqueado não pode decidir o próprio caso de auditoria"),
        Map.entry("audit_user_restricted", "um usuário auditado não altera auditorias nem decide o próprio caso"),
        Map.entry("audit_missing", "a AI AUDIT %s atribuída ao usuário não existe neste banco"),
        Map.entry("data_rule_audit_refused", "usuário com Data Rule não pode ler AUDIT_LOG nem AUDIT_CASES"),
        Map.entry("http_shard_not_implemented", "mover shard ainda não está implementado"),
        Map.entry("config_insecure_password", "a senha do root é a padrão (defina AXON_ROOT_PASSWORD)"),
        Map.entry("config_root_password_blank", "%s está em branco: defina uma senha ou remova a configuração"),
        Map.entry("config_tls_client_auth_invalid", "AXON_TLS_CLIENT_AUTH inválido: %s (use optional ou require)"),
        Map.entry("config_tls_client_auth_incomplete", "AXON_TLS_CLIENT_AUTH=require precisa de AXON_TLS_CERT, AXON_TLS_KEY, AXON_TLS_CA e da porta sem TLS desligada"),
        Map.entry("config_insecure_secret", "o segredo JWT é o padrão (defina AXON_SECRET)"),
        Map.entry("config_insecure_defaults", "recusando subir em %s com credenciais padrão: %s. Para liberar, defina AXON_ALLOW_INSECURE_DEFAULTS=true"),
        Map.entry("auth_scope_escalation", "não é permitido criar identidade de escopo maior que o seu"),
        Map.entry("auth_scope_forbidden", "operação fora do alcance do seu escopo"),
        Map.entry("data_rule_live_refused", "usuário com Data Rule não pode abrir LIVE SELECT"),
        Map.entry("event_scope_refused", "o corpo de um evento só lê e grava dados do banco da tabela (%s)"),
        Map.entry("definition_scope_refused", "uma expressão de esquema, de política ou de LIVE só lê dados do banco da tabela (%s)"),
        Map.entry("function_read_only", "uma função só lê dados: escrita, esquema, usuários e controle de sessão são recusados, também em subconsultas"),
        Map.entry("database_scope_refused", "o escopo do token não alcança o banco %s"),
        Map.entry("data_rule_export_refused", "usuário com Data Rule não pode exportar o banco"),
        Map.entry("audit_no_author", "o caso não guarda a identidade do autor: negue o caso e peça que o comando seja repetido"),
        Map.entry("audit_author_gone", "o autor do caso não existe mais: negue o caso"),
        Map.entry("auth_param_reserved", "a variável $%s é reservada e não pode ser definida numa sessão autenticada"),
        Map.entry("auth_initial_root_protected", "o usuário root inicial não pode ser apagado"),
        Map.entry("stmt_no_table", "Time Travel exige uma tabela no FROM"),
        Map.entry("stmt_no_wal", "Time Travel requer backend versionado (WAL)"),
        Map.entry("stmt_tt_invalid", "Time Travel TIMESTAMP inválido: %s"),
        Map.entry("stmt_tt_type", "Time Travel exige TIMESTAMP (datetime) ou COMMIT (number)"),
        Map.entry("rpc_invalid", "faltam credenciais para signin"),
        Map.entry("rpc_invalid_cred", "credenciais inválidas para signin"),
        Map.entry("rpc_needs_ns", "DEFINE USER no escopo NAMESPACE/DATABASE exige namespace selecionado"),
        Map.entry("rpc_needs_db", "DEFINE USER ON DATABASE exige banco selecionado"),
        Map.entry("rpc_needs_auth", "DEFINE USER exige PASSWORD, PASSHASH ou CERTIFICATE"),
        Map.entry("sql_keep_alive", "ok")
        ,Map.entry("cli_unknown_command", "comando desconhecido: %s")
        ,Map.entry("cli_ignored_flag", "flag ignorada: %s")
        ,Map.entry("server_started", "AxonBase %s iniciado em http://%s:%d (armazenamento=%s)")
        ,Map.entry("server_stopped_hint", "Para parar, pressione Ctrl+C")
        ,Map.entry("server_cluster", "cluster=%s node=%s raft=%s quorum=%d/%d")
        ,Map.entry("server_s3_restored", "Restaurado do S3 com sucesso")
        ,Map.entry("server_s3_empty", "Nenhum backup S3 encontrado, iniciando novo")
        ,Map.entry("server_s3_restore_refused", "a restauração do S3 pedida pela configuração falhou e o servidor não vai subir com a base incompleta: %s. Corrija a causa e suba de novo")
        ,Map.entry("server_s3_restore_interrupted", "uma restauração do S3 parou no meio e esta base está incompleta: apague o diretório de dados e suba de novo para repetir a restauração")
        ,Map.entry("server_s3_shutdown_error", "Erro no backup S3 durante desligamento: %s")
        ,Map.entry("server_usage", "Uso: axonbase start [--config axonbase.conf] [--path memory|<arquivo>] [--port 8000] [--secret <segredo>] [--user root] [--pass root] [--no-auth]")
        ,Map.entry("server_cluster_missing", "cluster_id requer node_id e raft_bind")
        ,Map.entry("server_cluster_backend", "cluster exige backend versionado; use path=memory ou WAL")
        ,Map.entry("server_env_path_ignored", "AXON_PATH=%s foi ignorado: a linha de comando abriu a base em %s")
        ,Map.entry("server_raft_state_ambiguous", "há estado do Raft em %s e em %s; o nó não sobe para não escolher o errado. Deixe só o diretório atual e mova o outro para fora (docs/cluster-raft.md)")
        ,Map.entry("server_raft_state_outside", "o estado do Raft continua em %s, fora do diretório de dados; num contêiner ele se perde ao recriar (docs/cluster-raft.md)")
        ,Map.entry("server_raft_state_missing", "a base já tem dados, mas não há estado do Raft em %s. Se este nó veio de um contêiner recriado, pare e leia docs/cluster-raft.md antes de atualizar os demais")
        ,Map.entry("server_truststore_adopt_failed", "não foi possível copiar os truststores do local antigo: %s")
        ,Map.entry("server_learner_requires", "AXON_RAFT_LEARNER exige cluster_id e armazenamento em disco")
        ,Map.entry("server_learner_restored", "learner restaurado até o índice %d a partir de %s")
        ,Map.entry("config_invalid", "configuração inválida em %s:%d")
        ,Map.entry("config_invalid_long", "long inválido: %s")
        ,Map.entry("config_invalid_int", "inteiro inválido: %s")
        ,Map.entry("config_invalid_port", "porta fora do intervalo: %s")
        ,Map.entry("config_invalid_bool", "booleano inválido: %s")
        ,Map.entry("server_invalid_address", "endereço inválido: %s")
        ,Map.entry("server_no_leader", "escrita recusada: nenhum líder conhecido neste momento")
        ,Map.entry("cert_store_required", "store JKS é obrigatório: /certificate/login/{jks}")
        ,Map.entry("cert_scope_required", "parâmetros ns e db são obrigatórios")
        ,Map.entry("cert_user_missing", "usuário de certificado não existe no escopo ativo")
        ,Map.entry("cert_user_mismatch", "o usuário informado não é o identificado pelo certificado")
        ,Map.entry("cert_fingerprint_required", "o certificado não identifica o usuário: só entra o usuário definido com o FINGERPRINT deste certificado")
        ,Map.entry("cert_rate_limited", "Nova credencial disponível em %d segundos. Cada credencial só pode ser gerada a cada 10 minutos.")

        ,Map.entry("audit_not_configured", "AI Audit não configurado. Defina AXON_AI_PROVIDER, AXON_AI_MODEL e AXON_AI_API_KEY.")
        ,Map.entry("audit_rule_gen_error", "Erro ao gerar regras pela IA: %s")
        ,Map.entry("audit_not_found", "AI AUDIT não encontrado: %s")
        ,Map.entry("audit_case_not_found", "AUDIT CASE não encontrado: %s")
        ,Map.entry("audit_case_resolved", "AUDIT CASE já foi resolvido (status=%s)")
        ,Map.entry("audit_exec_error", "Erro ao executar SQL autorizado: %s")
        ,Map.entry("audit_blocked", "Usuário bloqueado por AI Audit: %s")
        ,Map.entry("audit_danger", "Ação bloqueada por AI Audit (%s): operação classificada como DANGER")
        ,Map.entry("audit_warning", "Operação requer autorização através de SET AUDIT CASE")
        ,Map.entry("audit_parse_error", "Erro ao parsear regras da IA: %s")
        ,Map.entry("audit_invalid_rule", "Regra inválida: %s")
        ,Map.entry("auth_user_empty", "nome de usuário não pode ser vazio")
        ,Map.entry("auth_cert_user_password", "usuário de certificado não pode ter senha")
        ,Map.entry("auth_user_needs_salt", "usuário com senha exige salt e hash")
        ,Map.entry("auth_cert_empty", "certificado não pode ser vazio")
        ,Map.entry("auth_access_empty", "nome de access não pode ser vazio")
        ,Map.entry("auth_hash_unavailable", "SHA-256 não disponível")
        ,Map.entry("txn_inactive", "não há transação ativa")
        ,Map.entry("txn_index_changed", "um índice da tabela foi criado ou removido depois que a transação começou; refaça a transação")
        ,Map.entry("audit_provider_unsupported", "Provedor de IA não suportado: %s")
        ,Map.entry("audit_provider_error", "Erro do provedor de IA (%s): %s")
         ,Map.entry("audit_provider_response", "resposta inesperada do provedor de IA")
         ,Map.entry("control_kind_required", "kind do comando de controle é obrigatório")
         ,Map.entry("control_name_required", "name do comando de controle é obrigatório")
         ,Map.entry("control_auth_salt_hash_required", "salt e hash são obrigatórios no plano de controle")
         ,Map.entry("control_passhash_format", "PASSHASH deve ter o formato salt:hash")
         ,Map.entry("record_table_required", "tabela do record id não pode estar em branco")
         ,Map.entry("record_key_required", "chave do record id não pode ser nula")
         ,Map.entry("txn_savepoint_name_required", "savepoint sem nome")
         ,Map.entry("txn_savepoint_not_found", "savepoint inexistente: %s")
         ,Map.entry("txn_closed", "transação já fechada")
         ,Map.entry("stmt_join_select", "JOIN só é válido dentro de um SELECT")
         ,Map.entry("stmt_jks_server_only", "CREATE JKS só está disponível no servidor")
         ,Map.entry("stmt_ns_db_required", "ns e db são obrigatórios para acessar a base")
         ,Map.entry("stmt_scope_required", "nenhum namespace/database selecionado")
         ,Map.entry("stmt_database_export_missing", "database não encontrada para export: %s/%s")
         ,Map.entry("stmt_cluster_backup_invalid", "backup de cluster inválido")
         ,Map.entry("backup_segment_header_invalid", "o arquivo não começa com um segmento de backup v2 válido")
         ,Map.entry("backup_chain_invalid", "um incremental só restaura junto do completo e dos incrementais anteriores: o primeiro segmento precisa ser um backup completo")
         ,Map.entry("backup_chain_broken", "cadeia de backup quebrada no segmento %d: o incremental parte da versão %d, mas o segmento anterior termina na versão %d")
         ,Map.entry("backup_meta_missing", "segmento %d sem linha !meta")
         ,Map.entry("backup_meta_invalid", "manifesto inválido no segmento %s")
         ,Map.entry("backup_line_invalid", "linha inválida no segmento %d")
         ,Map.entry("backup_truncated", "segmento %d truncado: o arquivo termina antes da linha !end")
         ,Map.entry("backup_checksum", "checksum SHA-256 do segmento %d não confere: o arquivo foi alterado ou corrompido")
         ,Map.entry("backup_counts_mismatch", "contagens do segmento %d não conferem com o conteúdo")
         ,Map.entry("backup_since_ahead", "since (%d) é maior que a versão atual do motor (%d): a linhagem mudou, faça um backup completo")
         ,Map.entry("physical_unsupported", "backup físico só existe com o armazenamento RocksDB")
         ,Map.entry("physical_cluster", "em cluster o backup físico é criado num seguidor ou learner, não no líder nem durante eleição")
         ,Map.entry("physical_cluster_restore", "restore e importação de backup físico só valem em nó único")
         ,Map.entry("cluster_outcome_unknown", "desfecho desconhecido da escrita no grupo %s: ela pode ter sido confirmada ou ainda vir a ser; consulte o estado antes de repetir")
         ,Map.entry("physical_not_found", "backup físico %d não existe")
         ,Map.entry("physical_busy", "há operações em curso que não terminaram a tempo: tente de novo em instantes")
         ,Map.entry("physical_failed", "falha no backup físico: %s")
         ,Map.entry("physical_source_not_found", "a origem de importação %s não existe")
         ,Map.entry("physical_file_not_found", "arquivo do backup físico não existe: %s")
         ,Map.entry("physical_source_required", "a gravação de arquivo exige o parâmetro source (origem)")
         ,Map.entry("pitr_disabled", "o journal de PITR está desligado: ligue com AXON_PITR=on")
         ,Map.entry("pitr_invalid_instant", "instante inválido: %s (use ISO 8601, por exemplo 2026-11-26T14:32:10Z)")
         ,Map.entry("pitr_segment_not_found", "segmento do journal não existe: %s")
         ,Map.entry("pitr_no_base_stamp", "o backup físico %d não tem carimbo de tempo; tire um backup novo")
         ,Map.entry("pitr_base_too_new", "o backup físico %d já contém escritas posteriores a %s: escolha um backup mais antigo")
         ,Map.entry("pitr_unreachable", "o journal não cobre o instante pedido a partir do backup %d; último instante alcançável: %s")
         ,Map.entry("pitr_bad_journal", "journal ilegível: %s")
         ,Map.entry("pitr_unavailable", "AXON_PITR foi ignorado: o journal de PITR exige armazenamento RocksDB")
         ,Map.entry("txn_active", "já existe uma transação ativa")
         ,Map.entry("kv_scope_key_required", "kv precisa de ns, db e key")
         ,Map.entry("stmt_live_table_required", "LIVE SELECT precisa de uma tabela como origem")
         ,Map.entry("stmt_info_scope_unknown", "escopo INFO desconhecido: %s")
         ,Map.entry("stmt_info_namespace_required", "INFO FOR NAMESPACE exige namespace selecionado")
         ,Map.entry("stmt_info_table_required", "INFO FOR TABLE exige o nome da tabela")
         ,Map.entry("stmt_table_undefined", "tabela não definida: %s")
         ,Map.entry("stmt_saga_record_required", "SAGA via DATABASE LINK exige um record ID")
         ,Map.entry("stmt_saga_relate_link_unsupported", "RELATE por DATABASE LINK não é suportado dentro de uma SAGA: o CANCEL não teria como desfazer a aresta")
         ,Map.entry("stmt_database_link_missing", "database link não encontrado: %s")
         ,Map.entry("stmt_field_type_invalid", "tipo inválido para o campo '%s': esperado %s, recebido %s")
         ,Map.entry("stmt_column_check_other_column", "o CHECK da coluna '%s' só pode citar a própria coluna (citou '%s'). Para comparar colunas use um CHECK (...) da tabela no CREATE TABLE")
         ,Map.entry("stmt_add_constraint_unsupported", "ALTER TABLE ... ADD CONSTRAINT não é suportado. Declare o CHECK na coluna ou como CHECK (...) no CREATE TABLE")
         ,Map.entry("stmt_foreign_key_unsupported", "FOREIGN KEY no nível da tabela não é suportado. Use REFERENCES na própria coluna")
         ,Map.entry("stmt_primary_key_nullable", "a coluna '%s' faz parte da chave primária e não aceita NULL")
         ,Map.entry("stmt_define_field_not_null", "a coluna '%s' tem NOT NULL e DEFINE FIELD o retiraria. Use ALTER TABLE %s MODIFY COLUMN")
         ,Map.entry("stmt_modify_data_mismatch", "não é possível alterar a coluna '%s': o valor do registro %s não cabe em %s. Mude a coluna para any, converta os dados e então mude para o tipo desejado")
         ,Map.entry("stmt_modify_data_missing", "não é possível tornar a coluna '%s' NOT NULL: o registro %s não tem valor")
         ,Map.entry("stmt_drop_column_indexed", "a coluna '%s' é usada pelo índice '%s' (ou pela partição/TTL). Remova-o antes do DROP COLUMN")
         ,Map.entry("stmt_insert_rows", "INSERT grava objetos. Com VALUES, informe a lista de colunas: INSERT INTO tabela (a, b) VALUES (1, 2)")
         ,Map.entry("stmt_only_many", "ONLY exige no máximo um registro e o comando alcançou %s")
         ,Map.entry("stmt_return_unsupported", "RETURN %s não é suportado em %s. Use RETURN AFTER, RETURN NONE ou, em UPDATE, UPSERT e DELETE, RETURN BEFORE")
         ,Map.entry("stmt_window_invalid", "%s exige um número maior ou igual a zero, recebido %s")
         ,Map.entry("stmt_range_value", "um intervalo (a..b) só pode ser usado com IN, NOT IN ou CONTAINS")
         ,Map.entry("stmt_variable_undefined", "variável não definida: $%s")
         ,Map.entry("stmt_from_function", "o FROM só aceita a função type::record(tabela, chave)")
         ,Map.entry("stmt_aggregate_in_where", "agregação não é permitida no WHERE. Use GROUP BY ou GROUP ALL com HAVING")
         ,Map.entry("stmt_loose_field", "o campo '%s' não está agregado nem no GROUP BY")
         ,Map.entry("stmt_having_column", "HAVING só pode usar agregados e colunas agrupadas ('%s' não está agrupada). Para filtrar registros use WHERE")
         ,Map.entry("fn_arity", "a função %s espera %s argumento(s), recebeu %s")
         ,Map.entry("fn_argument_type", "a função %s espera %s, recebeu %s")
         ,Map.entry("stmt_field_type_unknown", "tipo desconhecido '%s' no campo '%s'. Tipos aceitos: any, string, int, float, number, decimal, bool, datetime, uuid, duration, bytes, array, set, object, record, record<tabela>, geometry, geometry<forma>, vector, vector<N>")
         ,Map.entry("storage_file_corrupted", "arquivo da base ilegível: formato não reconhecido")
         ,Map.entry("stmt_drop_column_referenced", "não é possível remover a coluna %s: ela é usada em %s; altere essa definição antes")
         ,Map.entry("stmt_assert_failed", "assert falhou no campo '%s' com %s")
         ,Map.entry("stmt_broken_reference", "referência quebrada: %s não existe em %s")
         ,Map.entry("stmt_time_travel_invalid", "Time Travel TIMESTAMP inválido: %s")
         ,Map.entry("stmt_database_link_error", "erro de database link: %s")
         ,Map.entry("stmt_database_link_namespace", "database link exige namespace selecionado")
         ,Map.entry("stmt_analyzer_missing", "analyzer não definido: %s")
         ,Map.entry("stmt_analyzer_in_use", "analyzer %s está em uso pelo índice %s da tabela %s; apague o índice antes (DROP INDEX %s ON TABLE %s)")
         ,Map.entry("stmt_access_needs_ns", "DEFINE ACCESS no escopo NAMESPACE/DATABASE exige namespace selecionado")
         ,Map.entry("stmt_access_needs_db", "DEFINE ACCESS ON DATABASE exige banco selecionado")
         ,Map.entry("stmt_link_needs_ns", "DEFINE DATABASE LINK exige namespace selecionado")
         ,Map.entry("stmt_link_drop_needs_ns", "DROP DATABASE LINK exige namespace selecionado")
         ,Map.entry("stmt_saga_missing", "SAGA não encontrada: %s")
         ,Map.entry("stmt_saga_inactive", "não há transação SAGA ativa para a correlação: %s")
         ,Map.entry("stmt_saga_other_name", "a SAGA %s não corresponde à correlação %s, aberta pela SAGA %s")
         ,Map.entry("fn_conversion_invalid", "valor inválido para a conversão %s: %s")
         ,Map.entry("audit_rules_not_stored", "a auditoria %s voltou sem regras (gravada por versão anterior): remova e crie de novo")
         ,Map.entry("user_drop_legacy", "há um DROP USER de %s gravado por versão anterior; se o usuário ainda existir, repita o DROP USER")
         ,Map.entry("stmt_saga_link_missing", "database link não encontrado para SAGA: %s")
         ,Map.entry("stmt_saga_participant_failed", "participante SAGA %s falhou durante %s: %s")
         ,Map.entry("stmt_data_rule_missing", "DATA RULE %s não encontrada")
         ,Map.entry("stmt_division_by_zero", "divisão por zero")
         ,Map.entry("arith_operand_type", "o operador '%s' exige números, mas recebeu %s")
         ,Map.entry("arith_out_of_range", "resultado de '%s' fora do intervalo numérico")
         ,Map.entry("stmt_function_unknown", "função desconhecida: %s")
         ,Map.entry("stmt_kv_scope_required", "kv:: precisa de namespace/database selecionado")
         ,Map.entry("stmt_kv_function_unknown", "função kv desconhecida: %s")
         ,Map.entry("stmt_graph_scope_required", "graph:: exige namespace e database selecionados")
         ,Map.entry("stmt_graph_record_ids_required", "graph:: exige dois record IDs")
         ,Map.entry("stmt_graph_function_unknown", "função graph desconhecida: %s")
         ,Map.entry("stmt_identifier_expected", "era esperado um identificador, encontrado %s")
         ,Map.entry("stmt_unique_index_violation", "violação de índice único '%s'")
         ,Map.entry("stmt_record_id_immutable", "o id do registro %s não pode ser alterado (recebido %s)")
         ,Map.entry("stmt_not_null_violation", "o campo '%s' da tabela '%s' não aceita nulo nem ausência")
         ,Map.entry("stmt_primary_key_violation", "chave primária repetida na tabela '%s' (%s)")
         ,Map.entry("stmt_unique_index_building", "índice único '%s' em construção neste nó, repita a escrita em instantes")
         ,Map.entry("stmt_table_check_violation", "CHECK da tabela '%s' recusou o registro: %s")
         ,Map.entry("stmt_path_unsupported", "caminho de SET não suportado: %s")
         ,Map.entry("stmt_path_not_object", "'%s' não é um objeto: não há campo para gravar dentro dele")
         ,Map.entry("stmt_path_not_array", "'%s' não é uma lista: não há posição para gravar dentro dela")
         ,Map.entry("stmt_path_index", "posição de lista inválida: %s")
         ,Map.entry("stmt_patch_invalid", "operação PATCH inválida: %s")
         ,Map.entry("stmt_patch_path_missing", "caminho PATCH inexistente: %s")
         ,Map.entry("stmt_patch_test_failed", "o teste do PATCH não conferiu: %s")
         ,Map.entry("stmt_import_too_large", "importação recusada, nada foi gravado: %d bytes passam do limite de transação de %d bytes. Divida o arquivo")
         ,Map.entry("stmt_import_transaction_control", "importação recusada, nada foi gravado: o arquivo não pode conter %s, porque ele já entra numa transação só")
         ,Map.entry("stmt_record_exists", "o registro %s já existe; use UPDATE ou UPSERT para alterá-lo")
         ,Map.entry("stmt_export_edge_unreadable", "a exportação não consegue representar a aresta '%s'")
         ,Map.entry("stmt_hash_algorithm_unavailable", "algoritmo de hash não disponível: %s")
         ,Map.entry("fn_timezone_invalid", "fuso horário inválido: %s (use por exemplo America/Sao_Paulo ou UTC)")
         ,Map.entry("fn_duration_invalid", "duração inválida: %s (use por exemplo 30s, 10m, 1h ou 1d)")
         ,Map.entry("parser_having_requires_group", "HAVING exige GROUP BY ou GROUP ALL")
         ,Map.entry("stmt_unrelate_link_unsupported", "UNRELATE ainda não funciona em DATABASE LINK")
         ,Map.entry("stmt_relate_separator", "RELATE não aceita | no tipo da aresta, na tabela nem no id: %s")
,Map.entry("embedding_missing", "embedding não definido: %s")
,Map.entry("embedding_in_use", "o embedding %s é usado pelo campo %s.%s; remova ou troque o campo antes")
,Map.entry("embedding_key_missing", "a variável de ambiente %s (chave do embedding %s) não está definida no servidor")
,Map.entry("embedding_host_not_allowed", "o host %s não é permitido para embeddings (AXON_EMBEDDING_ALLOWED_HOSTS)")
,Map.entry("embedding_key_env_not_allowed", "a variável de ambiente %s não pode ser chave de embedding (nomes AXON_ são reservados e AXON_EMBEDDING_ALLOWED_ENV, quando definida, lista as permitidas)")
,Map.entry("embedding_read_argument", "sessão somente leitura: o texto do embedding precisa estar escrito na consulta ou numa variável, nunca vir do registro")
,Map.entry("embedding_read_too_many", "sessão somente leitura: cada pedido envia no máximo %s textos diferentes ao provedor de embeddings")
,Map.entry("embedding_read_too_long", "sessão somente leitura: o texto do embedding passa do limite de %s caracteres")
,Map.entry("session_read_only_link", "sessão somente leitura: DATABASE LINK recusado")
,Map.entry("audit_unplaced_case", "o caso %s foi gravado sem o banco de dados de origem e só pode ser negado; peça o comando de novo")
,Map.entry("session_read_only_server_wide", "sessão somente leitura: esta consulta vale para o servidor inteiro e exige uma identidade de escopo ROOT")
,Map.entry("embedding_read_busy", "sessão somente leitura: as vagas de consulta ao provedor de embeddings estão ocupadas, tente de novo")
,Map.entry("info_root_scope", "INFO FOR ROOT exige uma identidade de escopo ROOT")
,Map.entry("embedding_url_invalid", "URL do embedding inválida: %s (use http:// ou https://)")
,Map.entry("embedding_http_error", "o provedor de embedding respondeu %s: %s")
,Map.entry("embedding_unreachable", "provedor de embedding inacessível (%s): %s")
,Map.entry("embedding_bad_response", "resposta inválida do provedor de embedding: %s")
,Map.entry("embedding_dimension_mismatch", "o embedding %s devolveu um vetor de dimensão %s, mas foi declarado com %s")
,Map.entry("embedding_field_type", "o campo %s com EMBEDDING precisa do tipo vector<%s> (dimensão do embedding %s)")
,Map.entry("embedding_source_not_text", "o campo de origem %s do embedding precisa ser texto")
,Map.entry("embedding_index_dimension", "o índice %s tem dimensão %s, mas o campo %s segue o embedding %s de dimensão %s")
,Map.entry("embedding_input_required", "vector::embed exige um texto")
,Map.entry("embedding_field_unknown", "o campo %s da tabela %s não segue nenhum embedding")
,Map.entry("embedding_provider_unsupported", "provedor de embedding não suportado: %s (use http)")
         ,Map.entry("rpc_parameters_required", "faltam parâmetros para %s")
         ,Map.entry("rpc_kv_set_value_required", "kv_set precisa de value (ns, db, key, value)")
         ,Map.entry("rpc_parameter_string", "parâmetro %d de %s não é uma string")
         ,Map.entry("rpc_select_parameters_required", "faltam parâmetros para select (what, where?)")
         ,Map.entry("rpc_select_empty", "select recebeu uma consulta vazia")
         ,Map.entry("rpc_data_method_unsupported", "método de dados não suportado: %s")
         ,Map.entry("rpc_identifier_string", "identificador deve ser uma string")
         ,Map.entry("rpc_identifier_invalid", "identificador inválido: %s")
         ,Map.entry("rpc_data_object", "dados devem ser um objeto")
         ,Map.entry("rpc_invalid_parameters", "parâmetros inválidos: %s")
         ,Map.entry("rpc_parse_error", "erro de parse: %s")
         ,Map.entry("rpc_request_invalid", "Requisição RPC inválida")
         ,Map.entry("rpc_scope_forbidden", "token sem permissão para o namespace/database selecionado")
         ,Map.entry("rpc_query_parameters_required", "faltam parâmetros para query")
         ,Map.entry("rpc_cert_handshake_unavailable", "handshake de certificado indisponível: servidor sem autenticação")
         ,Map.entry("rpc_truststore_unregistered", "truststore JKS não registrado: %s")
         ,Map.entry("rpc_live_parameters_required", "faltam parâmetros para live (tabela)")
         ,Map.entry("rpc_kill_parameters_required", "faltam parâmetros para kill (id da live query)")
         ,Map.entry("rpc_key_value_parameters_required", "faltam parâmetros para %s (key, value)")
         ,Map.entry("rpc_unset_parameters_required", "faltam parâmetros para unset (key)")
         ,Map.entry("rpc_signup_unavailable", "signup indisponível: servidor sem autenticação")
         ,Map.entry("rpc_signup_invalid", "credenciais inválidas para signup")
         ,Map.entry("rpc_signup_user_invalid", "credenciais inválidas para signup (user)")
         ,Map.entry("rpc_signup_scope_required", "falta escopo (ns/db) para signup")
         ,Map.entry("rpc_method_unsupported", "método não suportado: %s")
         ,Map.entry("rpc_certificate_begin_parameters", "faltam parâmetros para certificate.begin (store)")
         ,Map.entry("rpc_certificate_store_required", "store do certificado é obrigatório")
         ,Map.entry("rpc_certificate_complete_parameters", "faltam parâmetros para certificate.complete")
         ,Map.entry("rpc_certificate_user_required", "user deve ser um CPF ou CNPJ explícito")
         ,Map.entry("rpc_certificate_chain_required", "cadeia DER base64 é obrigatória")
         ,Map.entry("rpc_certificate_chain_invalid", "cadeia DER base64 inválida")
         ,Map.entry("rpc_certificate_field_required", "%s é obrigatório em certificate.complete")
         ,Map.entry("http_cluster_unconfigured", "cluster não configurado")
         ,Map.entry("http_cluster_leader_required", "só um líder pode administrar membros")
         ,Map.entry("http_body_address_required", "body precisa \"address\": \"<host:port>\"")
         ,Map.entry("http_json_invalid", "JSON inválido")
         ,Map.entry("http_body_object_required", "body precisa ser um objeto JSON")
         ,Map.entry("http_truststore_fields_required", "name, path e password são obrigatórios")
         ,Map.entry("http_shard_leader_required", "só o líder pode mover shards")
         ,Map.entry("http_shard_fields_required", "body precisa \"ns\", \"db\" e \"to\"")
         ,Map.entry("query_timeout", "query timeout excedido")
         ,Map.entry("query_cancelled", "consulta cancelada")
         ,Map.entry("txn_external_not_retried", "a escrita não foi gravada, mas o comando já chamou um serviço externo: confira antes de repetir (%s)")
         ,Map.entry("qos_queue_full", "consulta analítica recusada: a fila está cheia")
         ,Map.entry("qos_queue_timeout", "consulta analítica recusada: nenhuma vaga em %s ms")
         ,Map.entry("qos_budget", "consulta analítica passou do tempo máximo de %s ms")
         ,Map.entry("admin_activity_not_found", "consulta, sessão ou transação não encontrada (talvez já tenha terminado)")
         ,Map.entry("admin_activity_self", "não é possível encerrar a própria sessão")
         ,Map.entry("admin_activity_root", "sessões do usuário root não podem ser encerradas por aqui")
         ,Map.entry("admin_activity_busy", "a sessão está executando uma instrução; cancele-a antes")
         ,Map.entry("rpc_internal_error", "erro interno: %s")
         ,Map.entry("http_auth_success", "Autenticação concluída")
         ,Map.entry("mcp_body_invalid", "body inválido")
         ,Map.entry("mcp_method_required", "method obrigatório")
         ,Map.entry("mcp_parameters_invalid", "params inválidos")
         ,Map.entry("mcp_name_required", "name obrigatório")
         ,Map.entry("mcp_session_not_found", "sessão MCP não encontrada")
         ,Map.entry("mcp_tool_not_found", "tool não encontrada: %s")
         ,Map.entry("graphql_query_empty", "query vazia")
         ,Map.entry("rate_limit_exceeded", "limite de requisições excedido")
         ,Map.entry("cert_challenge_invalid", "desafio de certificado inválido ou expirado")
         ,Map.entry("cert_chain_missing", "cadeia de certificado ausente")
         ,Map.entry("cert_x509_invalid", "certificado X.509 inválido")
         ,Map.entry("cert_trust_anchors_missing", "JKS sem autoridades certificadoras confiáveis")
         ,Map.entry("cert_chain_rejected", "cadeia de certificado rejeitada")
         ,Map.entry("cert_revoked", "certificado revogado")
         ,Map.entry("cert_revocation_unavailable", "não foi possível verificar a revogação do certificado")
         ,Map.entry("cert_algorithm_unsupported", "algoritmo de certificado não suportado")
         ,Map.entry("cert_signature_invalid", "assinatura de certificado inválida")
         ,Map.entry("cert_signature_verify_failed", "não foi possível verificar assinatura de certificado")
         ,Map.entry("auth_signup_user_invalid", "usuário inválido para signup")
         ,Map.entry("auth_signup_user_exists", "o usuário já existe neste banco; signup não altera usuário existente")
         ,Map.entry("cert_store_name_path_required", "nome e caminho do JKS são obrigatórios")
         ,Map.entry("cert_store_password_required", "senha do JKS é obrigatória")
         ,Map.entry("cert_store_load_failed", "não foi possível carregar o JKS %s")
         ,Map.entry("jks_reload_failed", "truststore %s não pôde ser recarregado ao iniciar: %s")
         ,Map.entry("geo_h3_unavailable", "biblioteca nativa H3 indisponível: %s")
         ,Map.entry("geo_h3_too_many_cells", "%s geraria células demais (limite %s)")
        ,Map.entry("value_string_null", "valor de string não pode ser nulo")
        ,Map.entry("value_uuid_null", "valor de UUID não pode ser nulo")
        ,Map.entry("value_datetime_null", "valor de datetime não pode ser nulo")
        ,Map.entry("value_type_mismatch", "esperado %s, mas era %s")
        ,Map.entry("value_record_table_blank", "tabela do record id não pode estar em branco")
        ,Map.entry("value_record_key_null", "chave do record id não pode ser nula")
        ,Map.entry("value_duration_empty", "duração vazia")
        ,Map.entry("value_duration_unexpected_syntax", "sintaxe inesperada em '%s'")
        ,Map.entry("value_duration_invalid", "duração inválida: '%s'")
        ,Map.entry("json_parse_error", "erro JSON: %s")
        ,Map.entry("json_extra_content", "conteúdo extra após o valor JSON")
        ,Map.entry("json_unexpected_end", "fim inesperado da entrada")
        ,Map.entry("json_expected_object_key", "esperada string como chave de objeto")
        ,Map.entry("json_expected_object_separator", "esperado ',' ou '}' no objeto")
        ,Map.entry("json_invalid_decimal", "decimal inválido")
        ,Map.entry("json_invalid_base64", "bytes Base64 inválidos")
        ,Map.entry("json_invalid_datetime", "datetime inválido")
        ,Map.entry("json_invalid_uuid", "UUID inválido")
        ,Map.entry("json_invalid_record", "record inválido: %s")
        ,Map.entry("json_expected_array_separator", "esperado ',' ou ']' no array")
        ,Map.entry("json_invalid_number", "número JSON inválido: %s")
        ,Map.entry("json_invalid_number_empty", "número JSON inválido")
        ,Map.entry("json_truncated_unicode_escape", "escape Unicode truncado")
        ,Map.entry("json_invalid_unicode_escape", "escape Unicode inválido")
        ,Map.entry("json_invalid_escape", "escape JSON inválido: \\%s")
        ,Map.entry("json_unterminated_string", "string JSON não terminada")
        ,Map.entry("json_invalid_literal", "literal JSON inválido")
        ,Map.entry("json_expected_character", "esperado '%s', mas era '%s'")
        ,Map.entry("lexer_unterminated_block_comment", "comentário de bloco não fechado")
        ,Map.entry("lexer_unterminated_string", "string não fechada")
        ,Map.entry("lexer_unterminated_identifier", "identificador não fechado")
        ,Map.entry("lexer_unnamed_parameter", "parâmetro sem nome")
        ,Map.entry("lexer_unknown_duration_unit", "unidade de duração desconhecida: %s")
        ,Map.entry("lexer_unexpected_character", "caractere inesperado '%s'")
        ,Map.entry("lexer_parse_error", "erro de análise léxica na posição %d: %s")
        ,Map.entry("parser_expected_token", "esperado %s na posição %d, mas apareceu '%s'")
        ,Map.entry("parser_expected_keyword", "esperada a palavra-chave '%s' na posição %d")
        ,Map.entry("parser_unexpected_statement", "sentença inesperada na posição %d: '%s'")
        ,Map.entry("parser_unexpected_describe", "DESCRIBE inesperado na posição %d: '%s'")
        ,Map.entry("parser_unexpected_remove", "REMOVE inesperado na posição %d: '%s'")
        ,Map.entry("parser_show_data_expected_rules", "SHOW DATA esperava RULES na posição %d")
        ,Map.entry("parser_unexpected_show", "SHOW inesperado na posição %d: '%s'")
        ,Map.entry("parser_expected_word", "esperada a palavra '%s' na posição %d")
        ,Map.entry("parser_create_data_expected_rule", "CREATE DATA esperava RULE na posição %d")
        ,Map.entry("parser_select_expected_from", "SELECT esperava FROM")
        ,Map.entry("parser_join_expected_condition", "JOIN ON esperava '<campo> = <campo>'")
        ,Map.entry("parser_time_travel_expected_selector", "AT/BEFORE exige TIMESTAMP, COMMIT ou STATEMENT na posição %d")
        ,Map.entry("parser_live_expected_select", "LIVE SELECT esperava um SELECT")
        ,Map.entry("parser_explain_expected_select", "EXPLAIN esperava um SELECT")
        ,Map.entry("parser_unknown_permission_action", "ação de permissão não reconhecida: %s")
        ,Map.entry("parser_define_user_expected_credential", "DEFINE USER exige PASSWORD, PASSHASH ou CERTIFICATE")
        ,Map.entry("parser_unexpected_define", "DEFINE inesperado na posição %d: '%s'")
        ,Map.entry("parser_drop_data_expected_rule", "DROP DATA esperava RULE na posição %d")
        ,Map.entry("parser_unexpected_drop", "DROP inesperado na posição %d: '%s'")
         ,Map.entry("parser_delete_table", "DELETE TABLE não existe: use DROP TABLE %s para remover a tabela, ou DELETE %s para apagar os registros")
        ,Map.entry("parser_invalid_auth_target", "DEFINE USER/ACCESS exige ON ROOT, ON NAMESPACE ou ON DATABASE")
        ,Map.entry("parser_invalid_info", "INFO inválido na posição %d")
        ,Map.entry("parser_invalid_audit_case_status", "SET AUDIT CASE espera AUTHORIZED ou DENIED, mas apareceu '%s'")
        ,Map.entry("parser_invalid_record_key", "chave de record inválida na posição %d: '%s'")
        ,Map.entry("parser_unexpected_expression", "expressão inesperada na posição %d: '%s'")
        ,Map.entry("parser_invalid_literal", "literal inválido na posição %d")
        ,Map.entry("parser_join_outside_select", "JOIN só é válido dentro de um SELECT")
,Map.entry("parser_define_user_credential_count", "DEFINE USER exige exatamente um entre PASSWORD, PASSHASH ou CERTIFICATE")
          ,Map.entry("parser_fingerprint_requires_certificate", "FINGERPRINT exige CERTIFICATE")
          ,Map.entry("parser_unexpected_alter", "ALTER inesperado na posição %d: '%s'")
          ,Map.entry("parser_alter_table_no_ops", "ALTER TABLE exige ao menos uma operação (ADD, DROP, MODIFY COLUMN)")
          ,Map.entry("parser_unexpected_create", "CREATE inesperado na posição %d: '%s'")
          ,Map.entry("stmt_field_missing", "campo '%s' não encontrado na tabela '%s'")
          ,Map.entry("stmt_index_missing", "índice '%s' não encontrado")
          ,Map.entry("stmt_index_missing_on_table", "índice %s não definido na tabela %s")
          ,Map.entry("stmt_event_missing", "evento '%s' não encontrado")
          ,Map.entry("live_needs_channel", "LIVE SELECT precisa de um canal para os avisos: use o WebSocket (/rpc/ws)")
          ,Map.entry("stmt_fetch_unknown", "FETCH %s: a consulta não tem essa coluna")
          ,Map.entry("stmt_graph_direction", "sentido inválido: '%s' (use out, in ou both)")
          ,Map.entry("parser_no_timeout", "a cláusula TIMEOUT não existe")
          ,Map.entry("stmt_event_exists", "o evento %s já existe na tabela %s com outra definição; use DROP EVENT antes")
          ,Map.entry("stmt_index_exists", "o índice %s já existe na tabela %s com outra definição; use DROP INDEX antes")
          ,Map.entry("stmt_index_no_column", "índice %s: a coluna %s não existe na tabela %s")
          ,Map.entry("stmt_index_no_table", "índice %s: a tabela %s não existe")
          ,Map.entry("stmt_drop_ambiguous", "há mais de um %s chamado %s; diga a tabela com ON TABLE")
          ,Map.entry("stmt_join_column", "em consulta com JOIN escreva tabela.coluna: '%s' não identifica a tabela")
          ,Map.entry("stmt_join_alias", "%s aparece mais de uma vez no JOIN; dê um apelido diferente a cada uma")
          ,Map.entry("stmt_join_on", "a condição ON do JOIN deve ser tabela.campo = tabelaJuntada.campo")
          ,Map.entry("stmt_join_kind", "%s JOIN não é suportado; use JOIN ou LEFT JOIN")
          ,Map.entry("stmt_join_fetch", "FETCH não é aceito em consulta com JOIN")
          ,Map.entry("stmt_no_history", "consulta histórica (AT ou BEFORE) indisponível: o armazenamento não grava histórico")
         ,Map.entry("backup_s3_uri_required", "URI deve começar com s3://")
         ,Map.entry("backup_s3_upload_failed", "erro S3 no upload: %s")
         ,Map.entry("backup_s3_upload_stream_failed", "erro S3 no upload stream: %s")
         ,Map.entry("backup_s3_download_failed", "erro S3 no download: %s")
         ,Map.entry("backup_s3_list_failed", "erro S3 no listObjects: %s")
         ,Map.entry("backup_s3_delete_failed", "erro S3 no deleteObject: %s")
         ,Map.entry("backup_s3_connection_failed", "erro S3 abrindo conexão com %s: %s")
         ,Map.entry("backup_s3_signature_failed", "erro na assinatura AWS V4: %s")
         ,Map.entry("backup_s3_operation_failed", "erro S3 no %s: %d %s")
         ,Map.entry("backup_encrypt_failed", "falha na encriptação do backup: %s")
         ,Map.entry("backup_encryption_key_required", "backup encriptado exige AXON_S3_ENCRYPT_KEY")
         ,Map.entry("backup_encrypted_payload_missing", "backup encriptado sem payload")
         ,Map.entry("backup_encrypted_nonce_missing", "backup encriptado corrompido (nonce ausente)")
         ,Map.entry("backup_decrypt_failed", "falha na decriptação do backup: %s")
         ,Map.entry("crypto_sha256_unavailable", "SHA-256 indisponível")
         ,Map.entry("crypto_hmac_sha256_unavailable", "HmacSHA256 indisponível")
         ,Map.entry("database_link_query_failed", "consulta de database link falhou: HTTP %d %s")
         ,Map.entry("database_link_unknown_error", "erro desconhecido")
         ,Map.entry("database_link_remote_error", "erro remoto de database link: %s")
         ,Map.entry("database_link_connection_failed", "conexão de database link falhou: %s")
         ,Map.entry("saga_compensation_link_missing", "database link não encontrado para compensação: %s")
         ,Map.entry("saga_compensation_refused", "passo de SAGA não pode ser compensado com segurança: %s")
         ,Map.entry("saga_compensation_only", "a sessão de compensação de SAGA só executa a própria compensação")
         ,Map.entry("saga_scope_refused", "o escopo do token não alcança a SAGA %s")
         ,Map.entry("saga_compensation_not_applied", "o participante %s não removeu o registro: a compensação continua pendente")
         ,Map.entry("storage_version_conflict", "conflito de versão na chave '%s'")
         ,Map.entry("storage_phantom_read", "leitura fantasma no prefixo '%s': '%s'")
         ,Map.entry("rocksdb_open_failed", "falha ao abrir RocksDB em %s")
         ,Map.entry("rocksdb_column_family_missing", "família de colunas '%s' não encontrada na base existente")
         ,Map.entry("cluster_node_id_required", "node_id e cluster_id são obrigatórios")
         ,Map.entry("cluster_address_invalid", "endereço inválido: %s")
         ,Map.entry("cluster_database_group_missing", "database sem grupo: %s/%s")
         ,Map.entry("cluster_local_member_missing", "membro local ausente")
         ,Map.entry("cluster_members_required", "grupo precisa de membros")
         ,Map.entry("cluster_node_unknown", "nó desconhecido %s")
         ,Map.entry("cluster_group_required", "precisa de ao menos um grupo")
         ,Map.entry("cluster_raft_payload_invalid", "payload Raft inválido")
         ,Map.entry("cluster_raft_append_legacy", "payload Append legado")
         ,Map.entry("cluster_raft_append_invalid", "append Raft inválido")
         ,Map.entry("cluster_raft_listener_failed", "listener Raft falhou")
         ,Map.entry("jwt_sign_failed", "erro ao assinar JWT")
         ,Map.entry("cert_x509_unavailable", "X.509 indisponível")
          ,Map.entry("cert_fingerprint_failed", "não foi possível calcular fingerprint")
          ,Map.entry("jdbc_connection_failed", "erro ao conectar: %s")
          ,Map.entry("jdbc_prepare_call_unsupported", "prepareCall não é suportado")
          ,Map.entry("jdbc_connection_closed", "conexão fechada ou WebSocket desconectado")
          ,Map.entry("jdbc_execute_failed", "erro ao executar: %s")
          ,Map.entry("jdbc_unwrap_unsupported", "unwrap não suportado para %s")
          ,Map.entry("jdbc_join_saga_failed", "falha ao entrar na saga %s: %s")
          ,Map.entry("jdbc_leave_saga_failed", "falha ao sair da saga")
          ,Map.entry("jdbc_driver_registration_failed", "erro ao registrar driver JDBC AxonBase")
          ,Map.entry("jdbc_invalid_identifier", "identificador SQL inválido: %s")
          ,Map.entry("jdbc_statement_closed", "statement fechado")
          ,Map.entry("jdbc_param_not_set", "parâmetro %d não definido")
          ,Map.entry("jdbc_batch_failed", "falha no comando %d do lote: %s")
          ,Map.entry("jdbc_batch_query_refused", "consulta que devolve linhas não é aceita em lote")
          ,Map.entry("jdbc_batch_sql_on_prepared", "addBatch(String) não vale para PreparedStatement; defina os parâmetros e chame addBatch()")
          ,Map.entry("jdbc_feature_unsupported", "recurso não suportado pelo driver JDBC do AxonBase: %s")
          ,Map.entry("jdbc_param_invalid_index", "índice de parâmetro inválido: %d")
          ,Map.entry("jdbc_parent_logger_unsupported", "getParentLogger não é suportado")
          ,Map.entry("sdk_connect_failed", "falha ao conectar a %s: %s: %s")
          ,Map.entry("sdk_certificate_begin_response_invalid", "resposta certificate.begin inválida")
          ,Map.entry("sdk_certificate_complete_response_invalid", "resposta certificate.complete inválida")
          ,Map.entry("sdk_websocket_closed", "conexão WebSocket não está aberta")
          ,Map.entry("sdk_send_failed", "erro ao enviar %s")
          ,Map.entry("sdk_call_timeout", "tempo esgotado na chamada %s")
          ,Map.entry("sdk_call_interrupted", "chamada interrompida")
          ,Map.entry("sdk_call_execution_failed", "erro de execução em %s")
          ,Map.entry("sdk_rpc_response_invalid", "resposta RPC não é um objeto")
          ,Map.entry("sdk_server_error", "erro do servidor: %s")
          ,Map.entry("sdk_saga_already_begun", "SAGA já iniciada: %s")
          ,Map.entry("sdk_saga_begin_failed", "falha ao iniciar SAGA: %s")
          ,Map.entry("sdk_saga_not_begun", "SAGA não iniciada")
          ,Map.entry("sdk_saga_already_finished", "SAGA já finalizada")
          ,Map.entry("sdk_saga_commit_failed", "falha ao confirmar SAGA: %s")
          ,Map.entry("sdk_transaction_already_begun", "transação já iniciada: %s")
          ,Map.entry("sdk_transaction_not_begun", "transação não iniciada")
          ,Map.entry("sdk_transaction_already_finished", "transação já finalizada")
          ,Map.entry("sdk_axon_required", "axon não pode ser nulo")
          ,Map.entry("sdk_correlation_id_required", "correlationId não pode ser nulo")
          ,Map.entry("sdk_migration_directory_not_found", "diretório de migrações não encontrado: %s")
          ,Map.entry("sdk_migration_read_failed", "falha ao ler migração: %s")
          ,Map.entry("sdk_migration_checksum_changed", "checksum da migração alterado: %s")
          ,Map.entry("sdk_migration_duplicate_version", "versão de migração duplicada: %s")
          ,Map.entry("spring_saga_scope_required", "sagaScope não pode ser nulo")
          ,Map.entry("spring_transaction_manager_required", "transactionManager não pode ser nulo")
          ,Map.entry("spring_work_required", "work não pode ser nulo")
          ,Map.entry("spring_saga_name_required", "sagaName não pode estar em branco")
          ,Map.entry("spring_correlation_id_blank", "correlationId não pode estar em branco")
          ,Map.entry("spring_no_active_saga", "nenhuma SAGA ativa para a correlação: %s")
          ,Map.entry("spring_datasource_required", "dataSource não pode ser nulo")
          ,Map.entry("spring_join_saga_failed", "falha ao entrar na saga para correlação: %s")
          ,Map.entry("spring_ws_insecure_url", "URL insegura: use wss:// para conexões autenticadas")

    );

    private static final Map<String, String> EN = Map.ofEntries(
        Map.entry("cert_login_title", "Certificate Login"),
        Map.entry("cert_login_heading", "Digital Certificate Login"),
        Map.entry("cert_login_eyebrow", "AxonBase Secure Access"),
        Map.entry("cert_login_subtitle", "Certificate validated. Use this temporary credential to start a secure session."),
        Map.entry("cert_credential_ready", "Credential ready"),
        Map.entry("cert_credential_unavailable", "Credential unavailable"),
        Map.entry("cert_verified", "Verified"),
        Map.entry("cert_expires_template", "Expires in __SECONDS__ seconds"),
        Map.entry("cert_connection", "JDBC connection"),
        Map.entry("cert_copy_user", "Copy User"),
        Map.entry("cert_copy_password", "Copy Password"),
        Map.entry("cert_copied", "Copied!"),
        Map.entry("cert_user_label", "User (CPF/CNPJ)"),
        Map.entry("cert_password_label", "Temporary Password"),
        Map.entry("cert_expires", "Expires in %d seconds"),
        Map.entry("cert_instructions", "Instructions for DataGrip / JDBC"),
        Map.entry("cert_url_label", "URL"),
        Map.entry("cert_user_field", "User"),
        Map.entry("cert_password_field", "Password"),
        Map.entry("cert_ns_db", "Namespace and Database: choose the scope where the user is registered."),
        Map.entry("cert_no_chain", "This endpoint requires a digital certificate via mutual TLS (mTLS).<br><br>Configure the server with <code>AXON_TLS_CERT</code>, <code>AXON_TLS_KEY</code> and <code>AXON_TLS_CA</code> pointing to the JKS truststore.<br><br>Alternatively, use the RPC client with:<br><code>certificate.begin</code> and <code>certificate.complete</code>"),
        Map.entry("cert_no_user", "Certificate validated, but could not extract CPF/CNPJ automatically."),
        Map.entry("cert_invalid_cpf", "Invalid CPF/CNPJ: %s"),
        Map.entry("cert_confirm", "Confirm"),
        Map.entry("cert_type_cpf", "Enter CPF or CNPJ:"),
        Map.entry("cert_error", "Error: %s"),
        Map.entry("cert_store_not_found", "Truststore JKS <strong>%s</strong> not found. Register it via POST /admin/truststores."),
        Map.entry("auth_invalid", "invalid credentials"),
        Map.entry("auth_required", "user not authenticated"),
        Map.entry("auth_forbidden", "administration requires ROOT authentication"),
        Map.entry("auth_role_required", "operation requires the %s role"),
        Map.entry("session_read_only", "read-only session: write refused"),
        Map.entry("admin_restore_line_too_long", "backup line longer than %s bytes"),
        Map.entry("admin_restore_body_too_large", "backup body exceeds the accepted limit"),
        Map.entry("http_role_cap_invalid", "invalid Axon-Role-Cap: %s (use viewer or operator)"),
        Map.entry("admin_invalid_backup_type", "invalid backup type: use auto or full"),
        Map.entry("admin_backup_unconfigured", "S3 backup is not configured"),
        Map.entry("admin_backup_running", "a backup is already running"),
        Map.entry("admin_restore_confirm", "confirm the restore with confirm=true"),
        Map.entry("admin_restore_cluster", "restoring through this API is not supported in a cluster"),
        Map.entry("admin_restore_not_empty", "storage has data; use force=true to overwrite"),
        Map.entry("admin_restore_failed", "the restore failed"),
        Map.entry("admin_internal_error", "internal error"),
        Map.entry("admin_invalid_name", "invalid name: use letters, digits and underscore, starting with a letter"),
        Map.entry("admin_invalid_scope", "invalid scope: use ROOT, NAMESPACE or DATABASE"),
        Map.entry("admin_invalid_role", "invalid role"),
        Map.entry("admin_scope_params_required", "provide ns and db according to the scope"),
        Map.entry("admin_invalid_expiry", "expiresInDays must be between 1 and 3650"),
        Map.entry("admin_invalid_status", "invalid status"),
        Map.entry("admin_invalid_decision", "invalid decision: use AUTHORIZED or DENIED"),
        Map.entry("admin_invalid_from", "invalid from parameter: use RFC 3339 or epoch milliseconds"),
        Map.entry("admin_multipart_required", "send multipart/form-data with name, password and file"),
        Map.entry("admin_invalid_days", "days must be an integer"),
        Map.entry("admin_invalid_field", "invalid field: %s"),
        Map.entry("admin_param_required", "required parameter: %s"),
        Map.entry("admin_invalid_limit", "limit must be a positive integer"),
        Map.entry("admin_invalid_since", "since must be an RFC 3339 instant"),
        Map.entry("backup_stream_truncated", "encrypted backup is truncated or empty"),
        Map.entry("admin_invalid_export_type", "invalid export type: use full or incremental"),
        Map.entry("admin_invalid_since_version", "since must be the version (positive integer) returned in X-Axon-Backup-Version"),
        Map.entry("admin_backup_stream_invalid", "the body is not a valid .axbak backup: %s"),
        Map.entry("admin_field_required", "required field: %s"),
        Map.entry("admin_not_found", "resource not found"),
        Map.entry("audit_self_decision", "a blocked user cannot decide their own audit case"),
        Map.entry("audit_user_restricted", "an audited user cannot change audits or decide their own case"),
        Map.entry("audit_missing", "the AI AUDIT %s assigned to the user does not exist in this database"),
        Map.entry("data_rule_audit_refused", "a user with a data rule cannot read AUDIT_LOG or AUDIT_CASES"),
        Map.entry("http_shard_not_implemented", "moving shards is not implemented yet"),
        Map.entry("config_insecure_password", "the root password is the default (set AXON_ROOT_PASSWORD)"),
        Map.entry("config_root_password_blank", "%s is blank: set a password or remove the setting"),
        Map.entry("config_tls_client_auth_invalid", "invalid AXON_TLS_CLIENT_AUTH: %s (use optional or require)"),
        Map.entry("config_tls_client_auth_incomplete", "AXON_TLS_CLIENT_AUTH=require needs AXON_TLS_CERT, AXON_TLS_KEY, AXON_TLS_CA and the plain port turned off"),
        Map.entry("config_insecure_secret", "the JWT secret is the default (set AXON_SECRET)"),
        Map.entry("config_insecure_defaults", "refusing to start on %s with default credentials: %s. To allow it, set AXON_ALLOW_INSECURE_DEFAULTS=true"),
        Map.entry("auth_scope_escalation", "creating an identity with a broader scope than your own is not allowed"),
        Map.entry("auth_scope_forbidden", "this operation is outside your scope"),
        Map.entry("data_rule_live_refused", "a user with a data rule cannot open LIVE SELECT"),
        Map.entry("event_scope_refused", "an event body only reads and writes data of the table's database (%s)"),
        Map.entry("definition_scope_refused", "a schema, policy or LIVE expression only reads data of the table's database (%s)"),
        Map.entry("function_read_only", "a function only reads data: writes, schema, users and session control are refused, also in subqueries"),
        Map.entry("database_scope_refused", "the token scope does not reach the database %s"),
        Map.entry("data_rule_export_refused", "a user with a data rule cannot export the database"),
        Map.entry("audit_no_author", "the case does not store its author: deny it and ask for the command to be sent again"),
        Map.entry("audit_author_gone", "the author of this case no longer exists: deny the case"),
        Map.entry("auth_param_reserved", "the variable $%s is reserved and cannot be set in an authenticated session"),
        Map.entry("auth_initial_root_protected", "the initial root user cannot be dropped"),
        Map.entry("stmt_no_table", "Time Travel requires a table in FROM"),
        Map.entry("stmt_no_wal", "Time Travel requires a versioned backend (WAL)"),
        Map.entry("stmt_tt_invalid", "Time Travel invalid TIMESTAMP: %s"),
        Map.entry("stmt_tt_type", "Time Travel requires TIMESTAMP (datetime) or COMMIT (number)"),
        Map.entry("rpc_invalid", "missing credentials for signin"),
        Map.entry("rpc_invalid_cred", "invalid credentials for signin"),
        Map.entry("rpc_needs_ns", "DEFINE USER in NAMESPACE/DATABASE scope requires a selected namespace"),
        Map.entry("rpc_needs_db", "DEFINE USER ON DATABASE requires a selected database"),
        Map.entry("rpc_needs_auth", "DEFINE USER requires PASSWORD, PASSHASH or CERTIFICATE"),
        Map.entry("sql_keep_alive", "ok")
        ,Map.entry("cli_unknown_command", "unknown command: %s")
        ,Map.entry("cli_ignored_flag", "ignored flag: %s")
        ,Map.entry("server_started", "AxonBase %s started at http://%s:%d (storage=%s)")
        ,Map.entry("server_stopped_hint", "To stop, press Ctrl+C")
        ,Map.entry("server_cluster", "cluster=%s node=%s raft=%s quorum=%d/%d")
        ,Map.entry("server_s3_restored", "Restored successfully from S3")
        ,Map.entry("server_s3_empty", "No S3 backup found, starting a new database")
        ,Map.entry("server_s3_restore_refused", "the S3 restore requested by the configuration failed and the server will not start with an incomplete database: %s. Fix the cause and start again")
        ,Map.entry("server_s3_restore_interrupted", "an S3 restore stopped halfway and this database is incomplete: delete the data directory and start again to repeat the restore")
        ,Map.entry("server_s3_shutdown_error", "S3 backup error during shutdown: %s")
        ,Map.entry("server_usage", "Usage: axonbase start [--config axonbase.conf] [--path memory|<file>] [--port 8000] [--secret <secret>] [--user root] [--pass root] [--no-auth]")
        ,Map.entry("server_cluster_missing", "cluster_id requires node_id and raft_bind")
        ,Map.entry("server_cluster_backend", "cluster requires a versioned backend; use path=memory or WAL")
        ,Map.entry("server_env_path_ignored", "AXON_PATH=%s was ignored: the command line opened the database at %s")
        ,Map.entry("server_raft_state_ambiguous", "Raft state exists in both %s and %s; the node will not start rather than pick the wrong one. Keep only the current directory and move the other away (docs/cluster-raft.md)")
        ,Map.entry("server_raft_state_outside", "Raft state is still in %s, outside the data directory; in a container it is lost on recreation (docs/cluster-raft.md)")
        ,Map.entry("server_raft_state_missing", "the database already has data but there is no Raft state in %s. If this node comes from a recreated container, stop and read docs/cluster-raft.md before updating the others")
        ,Map.entry("server_truststore_adopt_failed", "could not copy the truststores from the old location: %s")
        ,Map.entry("server_learner_requires", "AXON_RAFT_LEARNER requires cluster_id and on-disk storage")
        ,Map.entry("server_learner_restored", "learner restored to index %d from %s")
        ,Map.entry("config_invalid", "invalid configuration at %s:%d")
        ,Map.entry("config_invalid_long", "invalid long: %s")
        ,Map.entry("config_invalid_int", "invalid integer: %s")
        ,Map.entry("config_invalid_port", "port out of range: %s")
        ,Map.entry("config_invalid_bool", "invalid boolean: %s")
        ,Map.entry("server_invalid_address", "invalid address: %s")
        ,Map.entry("server_no_leader", "write rejected: no leader is currently known")
        ,Map.entry("cert_store_required", "JKS store is required: /certificate/login/{jks}")
        ,Map.entry("cert_scope_required", "ns and db parameters are required")
        ,Map.entry("cert_user_missing", "certificate user does not exist in the active scope")
        ,Map.entry("cert_user_mismatch", "the given user is not the one identified by the certificate")
        ,Map.entry("cert_fingerprint_required", "the certificate does not identify the user: only a user defined with the FINGERPRINT of this certificate may sign in")
        ,Map.entry("cert_rate_limited", "New credential available in %d seconds. Each credential can only be generated every 10 minutes.")

        ,Map.entry("audit_not_configured", "AI Audit not configured. Set AXON_AI_PROVIDER, AXON_AI_MODEL and AXON_AI_API_KEY.")
        ,Map.entry("audit_rule_gen_error", "Error generating rules with AI: %s")
        ,Map.entry("audit_not_found", "AI AUDIT not found: %s")
        ,Map.entry("audit_case_not_found", "AUDIT CASE not found: %s")
        ,Map.entry("audit_case_resolved", "AUDIT CASE already resolved (status=%s)")
        ,Map.entry("audit_exec_error", "Error executing authorized SQL: %s")
        ,Map.entry("audit_blocked", "User blocked by AI Audit: %s")
        ,Map.entry("audit_danger", "Action blocked by AI Audit (%s): operation classified as DANGER")
        ,Map.entry("audit_warning", "Operation requires authorization via SET AUDIT CASE")
        ,Map.entry("audit_parse_error", "Error parsing AI rules: %s")
        ,Map.entry("audit_invalid_rule", "Invalid rule: %s")
        ,Map.entry("auth_user_empty", "username cannot be empty")
        ,Map.entry("auth_cert_user_password", "certificate user cannot have a password")
        ,Map.entry("auth_user_needs_salt", "password user requires salt and hash")
        ,Map.entry("auth_cert_empty", "certificate cannot be empty")
        ,Map.entry("auth_access_empty", "access name cannot be empty")
        ,Map.entry("auth_hash_unavailable", "SHA-256 unavailable")
        ,Map.entry("txn_inactive", "no active transaction")
        ,Map.entry("txn_index_changed", "an index of the table was created or dropped after the transaction started; retry the transaction")
        ,Map.entry("audit_provider_unsupported", "Unsupported AI provider: %s")
        ,Map.entry("audit_provider_error", "AI provider (%s) error: %s")
         ,Map.entry("audit_provider_response", "unexpected response from AI provider")
         ,Map.entry("control_kind_required", "control command kind is required")
         ,Map.entry("control_name_required", "control command name is required")
         ,Map.entry("control_auth_salt_hash_required", "salt and hash are required in the control plane")
         ,Map.entry("control_passhash_format", "PASSHASH must use the salt:hash format")
         ,Map.entry("record_table_required", "record ID table cannot be blank")
         ,Map.entry("record_key_required", "record ID key cannot be null")
         ,Map.entry("txn_savepoint_name_required", "savepoint name is required")
         ,Map.entry("txn_savepoint_not_found", "savepoint does not exist: %s")
         ,Map.entry("txn_closed", "transaction is already closed")
         ,Map.entry("stmt_join_select", "JOIN is only valid within a SELECT")
         ,Map.entry("stmt_jks_server_only", "CREATE JKS is only available on the server")
         ,Map.entry("stmt_ns_db_required", "ns and db are required to access the database")
         ,Map.entry("stmt_scope_required", "no namespace/database selected")
         ,Map.entry("stmt_database_export_missing", "database not found for export: %s/%s")
         ,Map.entry("stmt_cluster_backup_invalid", "invalid cluster backup")
         ,Map.entry("backup_segment_header_invalid", "the file does not start with a valid v2 backup segment")
         ,Map.entry("backup_chain_invalid", "an incremental only restores together with the full backup and the previous incrementals: the first segment must be a full backup")
         ,Map.entry("backup_chain_broken", "broken backup chain at segment %d: the incremental starts at version %d, but the previous segment ends at version %d")
         ,Map.entry("backup_meta_missing", "segment %d has no !meta line")
         ,Map.entry("backup_meta_invalid", "invalid manifest in segment %s")
         ,Map.entry("backup_line_invalid", "invalid line in segment %d")
         ,Map.entry("backup_truncated", "segment %d truncated: the file ends before the !end line")
         ,Map.entry("backup_checksum", "SHA-256 checksum of segment %d does not match: the file was altered or corrupted")
         ,Map.entry("backup_counts_mismatch", "counts of segment %d do not match the content")
         ,Map.entry("backup_since_ahead", "since (%d) is greater than the engine current version (%d): the lineage changed, take a full backup")
         ,Map.entry("physical_unsupported", "physical backup only exists with RocksDB storage")
         ,Map.entry("physical_cluster", "in a cluster the physical backup is created on a follower or learner, not on the leader nor during an election")
         ,Map.entry("physical_cluster_restore", "physical backup restore and import only apply to a single node")
         ,Map.entry("cluster_outcome_unknown", "unknown outcome of the write in group %s: it may have been committed or may still be; check the state before retrying")
         ,Map.entry("physical_not_found", "physical backup %d does not exist")
         ,Map.entry("physical_busy", "operations in progress did not finish in time: try again shortly")
         ,Map.entry("physical_failed", "physical backup failed: %s")
         ,Map.entry("physical_source_not_found", "the import source %s does not exist")
         ,Map.entry("physical_file_not_found", "physical backup file does not exist: %s")
         ,Map.entry("physical_source_required", "writing a file requires the source parameter")
         ,Map.entry("pitr_disabled", "the PITR journal is off: enable it with AXON_PITR=on")
         ,Map.entry("pitr_invalid_instant", "invalid instant: %s (use ISO 8601, for example 2026-11-26T14:32:10Z)")
         ,Map.entry("pitr_segment_not_found", "journal segment does not exist: %s")
         ,Map.entry("pitr_no_base_stamp", "physical backup %d has no timestamp; take a new backup")
         ,Map.entry("pitr_base_too_new", "physical backup %d already contains writes after %s: pick an older backup")
         ,Map.entry("pitr_unreachable", "the journal does not cover the requested instant from backup %d; latest reachable instant: %s")
         ,Map.entry("pitr_bad_journal", "unreadable journal: %s")
         ,Map.entry("pitr_unavailable", "AXON_PITR was ignored: the PITR journal requires RocksDB storage")
         ,Map.entry("txn_active", "there is already an active transaction")
         ,Map.entry("kv_scope_key_required", "kv requires ns, db, and key")
         ,Map.entry("stmt_live_table_required", "LIVE SELECT requires a source table")
         ,Map.entry("stmt_info_scope_unknown", "unknown INFO scope: %s")
         ,Map.entry("stmt_info_namespace_required", "INFO FOR NAMESPACE requires a selected namespace")
         ,Map.entry("stmt_info_table_required", "INFO FOR TABLE requires a table name")
         ,Map.entry("stmt_table_undefined", "table not defined: %s")
         ,Map.entry("stmt_saga_record_required", "SAGA through DATABASE LINK requires a record ID")
         ,Map.entry("stmt_saga_relate_link_unsupported", "RELATE through DATABASE LINK is not supported inside a SAGA: CANCEL could not undo the edge")
         ,Map.entry("stmt_database_link_missing", "database link not found: %s")
         ,Map.entry("stmt_field_type_invalid", "invalid type for field '%s': expected %s, received %s")
         ,Map.entry("stmt_column_check_other_column", "the CHECK of column '%s' can only refer to that column (it refers to '%s'). To compare columns use a table level CHECK (...) in CREATE TABLE")
         ,Map.entry("stmt_add_constraint_unsupported", "ALTER TABLE ... ADD CONSTRAINT is not supported. Declare the CHECK on the column or as CHECK (...) in CREATE TABLE")
         ,Map.entry("stmt_foreign_key_unsupported", "table level FOREIGN KEY is not supported. Use REFERENCES on the column itself")
         ,Map.entry("stmt_primary_key_nullable", "column '%s' is part of the primary key and cannot accept NULL")
         ,Map.entry("stmt_define_field_not_null", "column '%s' is NOT NULL and DEFINE FIELD would remove it. Use ALTER TABLE %s MODIFY COLUMN")
         ,Map.entry("stmt_modify_data_mismatch", "cannot alter column '%s': the value in record %s does not fit %s. Change the column to any, convert the data and then change it to the wanted type")
         ,Map.entry("stmt_modify_data_missing", "cannot make column '%s' NOT NULL: record %s has no value")
         ,Map.entry("stmt_drop_column_indexed", "column '%s' is used by index '%s' (or by partitioning/TTL). Remove it before DROP COLUMN")
         ,Map.entry("stmt_insert_rows", "INSERT writes objects. With VALUES, give the column list: INSERT INTO table (a, b) VALUES (1, 2)")
         ,Map.entry("stmt_only_many", "ONLY expects at most one record and the statement reached %s")
         ,Map.entry("stmt_return_unsupported", "RETURN %s is not supported in %s. Use RETURN AFTER, RETURN NONE or, in UPDATE, UPSERT and DELETE, RETURN BEFORE")
         ,Map.entry("stmt_window_invalid", "%s expects a number greater than or equal to zero, received %s")
         ,Map.entry("stmt_range_value", "a range (a..b) can only be used with IN, NOT IN or CONTAINS")
         ,Map.entry("stmt_variable_undefined", "undefined variable: $%s")
         ,Map.entry("stmt_from_function", "FROM only accepts the function type::record(table, key)")
         ,Map.entry("stmt_aggregate_in_where", "aggregation is not allowed in WHERE. Use GROUP BY or GROUP ALL with HAVING")
         ,Map.entry("stmt_loose_field", "field '%s' is neither aggregated nor in GROUP BY")
         ,Map.entry("stmt_having_column", "HAVING can only use aggregates and grouped columns ('%s' is not grouped). To filter records use WHERE")
         ,Map.entry("fn_arity", "function %s expects %s argument(s), received %s")
         ,Map.entry("fn_argument_type", "function %s expects %s, received %s")
         ,Map.entry("stmt_field_type_unknown", "unknown type '%s' for field '%s'. Accepted types: any, string, int, float, number, decimal, bool, datetime, uuid, duration, bytes, array, set, object, record, record<table>, geometry, geometry<shape>, vector, vector<N>")
         ,Map.entry("storage_file_corrupted", "unreadable database file: unrecognized format")
         ,Map.entry("stmt_drop_column_referenced", "cannot drop column %s: it is used by %s; change that definition first")
         ,Map.entry("stmt_assert_failed", "assertion failed for field '%s' with %s")
         ,Map.entry("stmt_broken_reference", "broken reference: %s does not exist in %s")
         ,Map.entry("stmt_time_travel_invalid", "invalid Time Travel TIMESTAMP: %s")
         ,Map.entry("stmt_database_link_error", "database link error: %s")
         ,Map.entry("stmt_database_link_namespace", "database link requires a selected namespace")
         ,Map.entry("stmt_analyzer_missing", "analyzer not defined: %s")
         ,Map.entry("stmt_analyzer_in_use", "analyzer %s is used by index %s of table %s; drop the index first (DROP INDEX %s ON TABLE %s)")
         ,Map.entry("stmt_access_needs_ns", "DEFINE ACCESS in NAMESPACE/DATABASE scope requires a selected namespace")
         ,Map.entry("stmt_access_needs_db", "DEFINE ACCESS ON DATABASE requires a selected database")
         ,Map.entry("stmt_link_needs_ns", "DEFINE DATABASE LINK requires a selected namespace")
         ,Map.entry("stmt_link_drop_needs_ns", "DROP DATABASE LINK requires a selected namespace")
         ,Map.entry("stmt_saga_missing", "SAGA not found: %s")
         ,Map.entry("stmt_saga_inactive", "no active SAGA transaction for correlation: %s")
         ,Map.entry("stmt_saga_other_name", "SAGA %s does not match correlation %s, opened by SAGA %s")
         ,Map.entry("fn_conversion_invalid", "invalid value for conversion %s: %s")
         ,Map.entry("audit_rules_not_stored", "audit %s was restored without rules (stored by an earlier version): drop it and create it again")
         ,Map.entry("user_drop_legacy", "a DROP USER for %s was stored by an earlier version; if the user still exists, run DROP USER again")
         ,Map.entry("stmt_saga_link_missing", "database link not found for SAGA: %s")
         ,Map.entry("stmt_saga_participant_failed", "SAGA participant %s failed during %s: %s")
         ,Map.entry("stmt_data_rule_missing", "DATA RULE %s not found")
         ,Map.entry("stmt_division_by_zero", "division by zero")
         ,Map.entry("arith_operand_type", "operator '%s' requires numbers, but got %s")
         ,Map.entry("arith_out_of_range", "result of '%s' is out of numeric range")
         ,Map.entry("stmt_function_unknown", "unknown function: %s")
         ,Map.entry("stmt_kv_scope_required", "kv:: requires a selected namespace/database")
         ,Map.entry("stmt_kv_function_unknown", "unknown kv function: %s")
         ,Map.entry("stmt_graph_scope_required", "graph:: requires a selected namespace and database")
         ,Map.entry("stmt_graph_record_ids_required", "graph:: requires two record IDs")
         ,Map.entry("stmt_graph_function_unknown", "unknown graph function: %s")
         ,Map.entry("stmt_identifier_expected", "expected an identifier, found %s")
         ,Map.entry("stmt_unique_index_violation", "unique index violation '%s'")
         ,Map.entry("stmt_record_id_immutable", "the id of record %s cannot be changed (received %s)")
         ,Map.entry("stmt_not_null_violation", "field '%s' of table '%s' cannot be null or absent")
         ,Map.entry("stmt_primary_key_violation", "duplicate primary key on table '%s' (%s)")
         ,Map.entry("stmt_unique_index_building", "unique index '%s' is still building on this node, retry the write shortly")
         ,Map.entry("stmt_table_check_violation", "CHECK of table '%s' rejected the record: %s")
         ,Map.entry("stmt_path_unsupported", "unsupported SET path: %s")
         ,Map.entry("stmt_path_not_object", "'%s' is not an object: there is no field to write inside it")
         ,Map.entry("stmt_path_not_array", "'%s' is not a list: there is no position to write inside it")
         ,Map.entry("stmt_path_index", "invalid list position: %s")
         ,Map.entry("stmt_patch_invalid", "invalid PATCH operation: %s")
         ,Map.entry("stmt_patch_path_missing", "PATCH path does not exist: %s")
         ,Map.entry("stmt_patch_test_failed", "PATCH test did not match: %s")
         ,Map.entry("stmt_import_too_large", "import refused, nothing was written: %d bytes exceed the transaction limit of %d bytes. Split the file")
         ,Map.entry("stmt_import_transaction_control", "import refused, nothing was written: the file cannot contain %s, because it already runs in a single transaction")
         ,Map.entry("stmt_record_exists", "record %s already exists; use UPDATE or UPSERT to change it")
         ,Map.entry("stmt_export_edge_unreadable", "the export cannot represent the edge '%s'")
         ,Map.entry("stmt_hash_algorithm_unavailable", "hash algorithm unavailable: %s")
         ,Map.entry("fn_timezone_invalid", "invalid time zone: %s (for example America/Sao_Paulo or UTC)")
         ,Map.entry("fn_duration_invalid", "invalid duration: %s (for example 30s, 10m, 1h or 1d)")
         ,Map.entry("parser_having_requires_group", "HAVING requires GROUP BY or GROUP ALL")
         ,Map.entry("stmt_unrelate_link_unsupported", "UNRELATE does not support DATABASE LINK yet")
         ,Map.entry("stmt_relate_separator", "RELATE does not accept | in the edge type, table or id: %s")
,Map.entry("embedding_missing", "embedding is not defined: %s")
,Map.entry("embedding_in_use", "embedding %s is used by field %s.%s; drop or change the field first")
,Map.entry("embedding_key_missing", "environment variable %s (key of embedding %s) is not set on the server")
,Map.entry("embedding_host_not_allowed", "host %s is not allowed for embeddings (AXON_EMBEDDING_ALLOWED_HOSTS)")
,Map.entry("embedding_key_env_not_allowed", "environment variable %s cannot be an embedding key (AXON_ names are reserved and AXON_EMBEDDING_ALLOWED_ENV, when set, lists the allowed ones)")
,Map.entry("embedding_read_argument", "read-only session: the embedding text must be written in the query or come from a variable, never from a record")
,Map.entry("embedding_read_too_many", "read-only session: each request sends at most %s different texts to the embedding provider")
,Map.entry("embedding_read_too_long", "read-only session: the embedding text is longer than %s characters")
,Map.entry("session_read_only_link", "read-only session: DATABASE LINK refused")
,Map.entry("audit_unplaced_case", "case %s was stored without its database of origin and can only be denied; send the statement again")
,Map.entry("session_read_only_server_wide", "read-only session: this query covers the whole server and requires an identity with ROOT scope")
,Map.entry("embedding_read_busy", "read-only session: the embedding provider query slots are busy, try again")
,Map.entry("info_root_scope", "INFO FOR ROOT requires an identity with ROOT scope")
,Map.entry("embedding_url_invalid", "invalid embedding URL: %s (use http:// or https://)")
,Map.entry("embedding_http_error", "the embedding provider answered %s: %s")
,Map.entry("embedding_unreachable", "embedding provider unreachable (%s): %s")
,Map.entry("embedding_bad_response", "invalid response from the embedding provider: %s")
,Map.entry("embedding_dimension_mismatch", "embedding %s returned a vector of dimension %s, but it was declared with %s")
,Map.entry("embedding_field_type", "field %s with EMBEDDING needs type vector<%s> (embedding dimension %s)")
,Map.entry("embedding_source_not_text", "the source field %s of the embedding must be text")
,Map.entry("embedding_index_dimension", "index %s has dimension %s, but field %s follows embedding %s of dimension %s")
,Map.entry("embedding_input_required", "vector::embed requires a text")
,Map.entry("embedding_field_unknown", "field %s of table %s does not follow any embedding")
,Map.entry("embedding_provider_unsupported", "unsupported embedding provider: %s (use http)")
         ,Map.entry("rpc_parameters_required", "missing parameters for %s")
         ,Map.entry("rpc_kv_set_value_required", "kv_set requires value (ns, db, key, value)")
         ,Map.entry("rpc_parameter_string", "parameter %d of %s must be a string")
         ,Map.entry("rpc_select_parameters_required", "missing parameters for select (what, where?)")
         ,Map.entry("rpc_select_empty", "select received an empty query")
         ,Map.entry("rpc_data_method_unsupported", "unsupported data method: %s")
         ,Map.entry("rpc_identifier_string", "identifier must be a string")
         ,Map.entry("rpc_identifier_invalid", "invalid identifier: %s")
         ,Map.entry("rpc_data_object", "data must be an object")
         ,Map.entry("rpc_invalid_parameters", "invalid parameters: %s")
         ,Map.entry("rpc_parse_error", "parse error: %s")
         ,Map.entry("rpc_request_invalid", "Invalid RPC request")
         ,Map.entry("rpc_scope_forbidden", "token lacks permission for the selected namespace/database")
         ,Map.entry("rpc_query_parameters_required", "missing parameters for query")
         ,Map.entry("rpc_cert_handshake_unavailable", "certificate handshake unavailable: server authentication is disabled")
         ,Map.entry("rpc_truststore_unregistered", "JKS truststore not registered: %s")
         ,Map.entry("rpc_live_parameters_required", "missing parameters for live (table)")
         ,Map.entry("rpc_kill_parameters_required", "missing parameters for kill (live query id)")
         ,Map.entry("rpc_key_value_parameters_required", "missing parameters for %s (key, value)")
         ,Map.entry("rpc_unset_parameters_required", "missing parameters for unset (key)")
         ,Map.entry("rpc_signup_unavailable", "signup unavailable: server authentication is disabled")
         ,Map.entry("rpc_signup_invalid", "invalid signup credentials")
         ,Map.entry("rpc_signup_user_invalid", "invalid signup credentials (user)")
         ,Map.entry("rpc_signup_scope_required", "signup requires scope (ns/db)")
         ,Map.entry("rpc_method_unsupported", "unsupported method: %s")
         ,Map.entry("rpc_certificate_begin_parameters", "missing parameters for certificate.begin (store)")
         ,Map.entry("rpc_certificate_store_required", "certificate store is required")
         ,Map.entry("rpc_certificate_complete_parameters", "missing parameters for certificate.complete")
         ,Map.entry("rpc_certificate_user_required", "user must be an explicit CPF or CNPJ")
         ,Map.entry("rpc_certificate_chain_required", "base64 DER chain is required")
         ,Map.entry("rpc_certificate_chain_invalid", "invalid base64 DER chain")
         ,Map.entry("rpc_certificate_field_required", "%s is required in certificate.complete")
         ,Map.entry("http_cluster_unconfigured", "cluster is not configured")
         ,Map.entry("http_cluster_leader_required", "only a leader can manage members")
         ,Map.entry("http_body_address_required", "body requires \"address\": \"<host:port>\"")
         ,Map.entry("http_json_invalid", "invalid JSON")
         ,Map.entry("http_body_object_required", "body must be a JSON object")
         ,Map.entry("http_truststore_fields_required", "name, path, and password are required")
         ,Map.entry("http_shard_leader_required", "only the leader can move shards")
         ,Map.entry("http_shard_fields_required", "body requires \"ns\", \"db\", and \"to\"")
         ,Map.entry("query_timeout", "query timeout exceeded")
         ,Map.entry("query_cancelled", "query cancelled")
         ,Map.entry("txn_external_not_retried", "the write was not committed, but the statement already called an external service: check before retrying (%s)")
         ,Map.entry("qos_queue_full", "analytical query rejected: the queue is full")
         ,Map.entry("qos_queue_timeout", "analytical query rejected: no slot within %s ms")
         ,Map.entry("qos_budget", "analytical query exceeded the %s ms time limit")
         ,Map.entry("admin_activity_not_found", "query, session or transaction not found (it may have already finished)")
         ,Map.entry("admin_activity_self", "you cannot end your own session")
         ,Map.entry("admin_activity_root", "root sessions cannot be ended here")
         ,Map.entry("admin_activity_busy", "the session is running a statement; cancel it first")
         ,Map.entry("rpc_internal_error", "internal error: %s")
         ,Map.entry("http_auth_success", "Authentication succeeded")
         ,Map.entry("mcp_body_invalid", "invalid body")
         ,Map.entry("mcp_method_required", "method is required")
         ,Map.entry("mcp_parameters_invalid", "invalid params")
         ,Map.entry("mcp_name_required", "name is required")
         ,Map.entry("mcp_session_not_found", "MCP session not found")
         ,Map.entry("mcp_tool_not_found", "tool not found: %s")
         ,Map.entry("graphql_query_empty", "empty query")
         ,Map.entry("rate_limit_exceeded", "request rate limit exceeded")
         ,Map.entry("cert_challenge_invalid", "invalid or expired certificate challenge")
         ,Map.entry("cert_chain_missing", "certificate chain is missing")
         ,Map.entry("cert_x509_invalid", "invalid X.509 certificate")
         ,Map.entry("cert_trust_anchors_missing", "JKS has no trusted certificate authorities")
         ,Map.entry("cert_chain_rejected", "certificate chain rejected")
         ,Map.entry("cert_revoked", "certificate has been revoked")
         ,Map.entry("cert_revocation_unavailable", "certificate revocation status could not be verified")
         ,Map.entry("cert_algorithm_unsupported", "unsupported certificate algorithm")
         ,Map.entry("cert_signature_invalid", "invalid certificate signature")
         ,Map.entry("cert_signature_verify_failed", "could not verify certificate signature")
         ,Map.entry("auth_signup_user_invalid", "invalid user for signup")
         ,Map.entry("auth_signup_user_exists", "the user already exists in this database; signup does not change an existing user")
         ,Map.entry("cert_store_name_path_required", "JKS name and path are required")
         ,Map.entry("cert_store_password_required", "JKS password is required")
         ,Map.entry("cert_store_load_failed", "could not load JKS %s")
         ,Map.entry("jks_reload_failed", "truststore %s could not be reloaded at startup: %s")
         ,Map.entry("geo_h3_unavailable", "H3 native library unavailable: %s")
         ,Map.entry("geo_h3_too_many_cells", "%s would produce too many cells (limit %s)")
        ,Map.entry("value_string_null", "string value cannot be null")
        ,Map.entry("value_uuid_null", "UUID value cannot be null")
        ,Map.entry("value_datetime_null", "datetime value cannot be null")
        ,Map.entry("value_type_mismatch", "expected %s but was %s")
        ,Map.entry("value_record_table_blank", "record ID table cannot be blank")
        ,Map.entry("value_record_key_null", "record ID key cannot be null")
        ,Map.entry("value_duration_empty", "duration is empty")
        ,Map.entry("value_duration_unexpected_syntax", "unexpected syntax in '%s'")
        ,Map.entry("value_duration_invalid", "invalid duration: '%s'")
        ,Map.entry("json_parse_error", "JSON error: %s")
        ,Map.entry("json_extra_content", "extra content after JSON value")
        ,Map.entry("json_unexpected_end", "unexpected end of input")
        ,Map.entry("json_expected_object_key", "expected string as object key")
        ,Map.entry("json_expected_object_separator", "expected ',' or '}' in object")
        ,Map.entry("json_invalid_decimal", "invalid decimal")
        ,Map.entry("json_invalid_base64", "invalid Base64 bytes")
        ,Map.entry("json_invalid_datetime", "invalid datetime")
        ,Map.entry("json_invalid_uuid", "invalid UUID")
        ,Map.entry("json_invalid_record", "invalid record: %s")
        ,Map.entry("json_expected_array_separator", "expected ',' or ']' in array")
        ,Map.entry("json_invalid_number", "invalid JSON number: %s")
        ,Map.entry("json_invalid_number_empty", "invalid JSON number")
        ,Map.entry("json_truncated_unicode_escape", "truncated Unicode escape")
        ,Map.entry("json_invalid_unicode_escape", "invalid Unicode escape")
        ,Map.entry("json_invalid_escape", "invalid JSON escape: \\%s")
        ,Map.entry("json_unterminated_string", "unterminated JSON string")
        ,Map.entry("json_invalid_literal", "invalid JSON literal")
        ,Map.entry("json_expected_character", "expected '%s' but was '%s'")
        ,Map.entry("lexer_unterminated_block_comment", "unterminated block comment")
        ,Map.entry("lexer_unterminated_string", "unterminated string")
        ,Map.entry("lexer_unterminated_identifier", "unterminated identifier")
        ,Map.entry("lexer_unnamed_parameter", "unnamed parameter")
        ,Map.entry("lexer_unknown_duration_unit", "unknown duration unit: %s")
        ,Map.entry("lexer_unexpected_character", "unexpected character '%s'")
        ,Map.entry("lexer_parse_error", "lexical analysis error at position %d: %s")
        ,Map.entry("parser_expected_token", "expected %s at position %d but found '%s'")
        ,Map.entry("parser_expected_keyword", "expected keyword '%s' at position %d")
        ,Map.entry("parser_unexpected_statement", "unexpected statement at position %d: '%s'")
        ,Map.entry("parser_unexpected_describe", "unexpected DESCRIBE at position %d: '%s'")
        ,Map.entry("parser_unexpected_remove", "unexpected REMOVE at position %d: '%s'")
        ,Map.entry("parser_show_data_expected_rules", "SHOW DATA expected RULES at position %d")
        ,Map.entry("parser_unexpected_show", "unexpected SHOW at position %d: '%s'")
        ,Map.entry("parser_expected_word", "expected word '%s' at position %d")
        ,Map.entry("parser_create_data_expected_rule", "CREATE DATA expected RULE at position %d")
        ,Map.entry("parser_select_expected_from", "SELECT expected FROM")
        ,Map.entry("parser_join_expected_condition", "JOIN ON expected '<field> = <field>'")
        ,Map.entry("parser_time_travel_expected_selector", "AT/BEFORE requires TIMESTAMP, COMMIT, or STATEMENT at position %d")
        ,Map.entry("parser_live_expected_select", "LIVE SELECT expected a SELECT")
        ,Map.entry("parser_explain_expected_select", "EXPLAIN expected a SELECT")
        ,Map.entry("parser_unknown_permission_action", "unknown permission action: %s")
        ,Map.entry("parser_define_user_expected_credential", "DEFINE USER requires PASSWORD, PASSHASH, or CERTIFICATE")
        ,Map.entry("parser_unexpected_define", "unexpected DEFINE at position %d: '%s'")
        ,Map.entry("parser_drop_data_expected_rule", "DROP DATA expected RULE at position %d")
        ,Map.entry("parser_unexpected_drop", "unexpected DROP at position %d: '%s'")
         ,Map.entry("parser_delete_table", "DELETE TABLE does not exist: use DROP TABLE %s to remove the table, or DELETE %s to delete its records")
        ,Map.entry("parser_invalid_auth_target", "DEFINE USER/ACCESS requires ON ROOT, ON NAMESPACE, or ON DATABASE")
        ,Map.entry("parser_invalid_info", "invalid INFO at position %d")
        ,Map.entry("parser_invalid_audit_case_status", "SET AUDIT CASE expects AUTHORIZED or DENIED but found '%s'")
        ,Map.entry("parser_invalid_record_key", "invalid record key at position %d: '%s'")
        ,Map.entry("parser_unexpected_expression", "unexpected expression at position %d: '%s'")
        ,Map.entry("parser_invalid_literal", "invalid literal at position %d")
        ,Map.entry("parser_join_outside_select", "JOIN is only valid within a SELECT")
,Map.entry("parser_define_user_credential_count", "DEFINE USER requires exactly one of PASSWORD, PASSHASH, or CERTIFICATE")
          ,Map.entry("parser_fingerprint_requires_certificate", "FINGERPRINT requires CERTIFICATE")
          ,Map.entry("parser_unexpected_alter", "unexpected ALTER at position %d: '%s'")
          ,Map.entry("parser_alter_table_no_ops", "ALTER TABLE requires at least one operation (ADD, DROP, MODIFY COLUMN)")
          ,Map.entry("parser_unexpected_create", "unexpected CREATE at position %d: '%s'")
          ,Map.entry("stmt_field_missing", "field '%s' not found in table '%s'")
          ,Map.entry("stmt_index_missing", "index '%s' not found")
          ,Map.entry("stmt_index_missing_on_table", "index %s not defined on table %s")
          ,Map.entry("stmt_event_missing", "event '%s' not found")
          ,Map.entry("live_needs_channel", "LIVE SELECT needs a channel for notifications: use the WebSocket (/rpc/ws)")
          ,Map.entry("stmt_fetch_unknown", "FETCH %s: the query has no such column")
          ,Map.entry("stmt_graph_direction", "invalid direction: '%s' (use out, in or both)")
          ,Map.entry("parser_no_timeout", "there is no TIMEOUT clause")
          ,Map.entry("stmt_event_exists", "event %s already exists on table %s with another definition; use DROP EVENT first")
          ,Map.entry("stmt_index_exists", "index %s already exists on table %s with another definition; use DROP INDEX first")
          ,Map.entry("stmt_index_no_column", "index %s: column %s does not exist in table %s")
          ,Map.entry("stmt_index_no_table", "index %s: table %s does not exist")
          ,Map.entry("stmt_drop_ambiguous", "more than one %s is named %s; name the table with ON TABLE")
          ,Map.entry("stmt_join_column", "in a query with JOIN write table.column: '%s' does not name a table")
          ,Map.entry("stmt_join_alias", "%s appears more than once in the JOIN; give each a distinct apelido (alias)")
          ,Map.entry("stmt_join_on", "the JOIN ON condition must be table.column = joinedTable.column")
          ,Map.entry("stmt_join_kind", "%s JOIN is not supported; use JOIN or LEFT JOIN")
          ,Map.entry("stmt_join_fetch", "FETCH is not accepted in a query with JOIN")
          ,Map.entry("stmt_no_history", "historical query (AT or BEFORE) unavailable: the storage does not record history")
         ,Map.entry("backup_s3_uri_required", "URI must start with s3://")
         ,Map.entry("backup_s3_upload_failed", "S3 upload error: %s")
         ,Map.entry("backup_s3_upload_stream_failed", "S3 stream upload error: %s")
         ,Map.entry("backup_s3_download_failed", "S3 download error: %s")
         ,Map.entry("backup_s3_list_failed", "S3 listObjects error: %s")
         ,Map.entry("backup_s3_delete_failed", "S3 deleteObject error: %s")
         ,Map.entry("backup_s3_connection_failed", "S3 connection error opening %s: %s")
         ,Map.entry("backup_s3_signature_failed", "AWS V4 signing error: %s")
         ,Map.entry("backup_s3_operation_failed", "S3 %s error: %d %s")
         ,Map.entry("backup_encrypt_failed", "backup encryption failed: %s")
         ,Map.entry("backup_encryption_key_required", "encrypted backup requires AXON_S3_ENCRYPT_KEY")
         ,Map.entry("backup_encrypted_payload_missing", "encrypted backup has no payload")
         ,Map.entry("backup_encrypted_nonce_missing", "encrypted backup is corrupt (missing nonce)")
         ,Map.entry("backup_decrypt_failed", "backup decryption failed: %s")
         ,Map.entry("crypto_sha256_unavailable", "SHA-256 unavailable")
         ,Map.entry("crypto_hmac_sha256_unavailable", "HmacSHA256 unavailable")
         ,Map.entry("database_link_query_failed", "database link query failed: HTTP %d %s")
         ,Map.entry("database_link_unknown_error", "unknown error")
         ,Map.entry("database_link_remote_error", "database link remote error: %s")
         ,Map.entry("database_link_connection_failed", "database link connection failed: %s")
         ,Map.entry("saga_compensation_link_missing", "database link not found for compensation: %s")
         ,Map.entry("saga_compensation_refused", "saga step cannot be compensated safely: %s")
         ,Map.entry("saga_compensation_only", "a saga compensation session only runs its own compensation")
         ,Map.entry("saga_scope_refused", "the token scope does not reach the saga %s")
         ,Map.entry("saga_compensation_not_applied", "participant %s did not remove the record: compensation is still pending")
         ,Map.entry("storage_version_conflict", "version conflict on key '%s'")
         ,Map.entry("storage_phantom_read", "phantom read in prefix '%s': '%s'")
         ,Map.entry("rocksdb_open_failed", "failed to open RocksDB at %s")
         ,Map.entry("rocksdb_column_family_missing", "column family '%s' not found in existing database")
         ,Map.entry("cluster_node_id_required", "node_id and cluster_id are required")
         ,Map.entry("cluster_address_invalid", "invalid address: %s")
         ,Map.entry("cluster_database_group_missing", "database has no group: %s/%s")
         ,Map.entry("cluster_local_member_missing", "local member is missing")
         ,Map.entry("cluster_members_required", "group requires members")
         ,Map.entry("cluster_node_unknown", "unknown node %s")
         ,Map.entry("cluster_group_required", "at least one group is required")
         ,Map.entry("cluster_raft_payload_invalid", "invalid Raft payload")
         ,Map.entry("cluster_raft_append_legacy", "legacy Append payload")
         ,Map.entry("cluster_raft_append_invalid", "invalid Raft append")
         ,Map.entry("cluster_raft_listener_failed", "Raft listener failed")
         ,Map.entry("jwt_sign_failed", "JWT signing failed")
         ,Map.entry("cert_x509_unavailable", "X.509 unavailable")
          ,Map.entry("cert_fingerprint_failed", "could not calculate fingerprint")
          ,Map.entry("jdbc_connection_failed", "failed to connect: %s")
          ,Map.entry("jdbc_prepare_call_unsupported", "prepareCall is not supported")
          ,Map.entry("jdbc_connection_closed", "connection is closed or WebSocket is disconnected")
          ,Map.entry("jdbc_execute_failed", "failed to execute: %s")
          ,Map.entry("jdbc_unwrap_unsupported", "unwrap not supported for %s")
          ,Map.entry("jdbc_join_saga_failed", "failed to join saga %s: %s")
          ,Map.entry("jdbc_leave_saga_failed", "failed to leave saga")
,Map.entry("jdbc_driver_registration_failed", "failed to register AxonBase JDBC driver")
          ,Map.entry("jdbc_invalid_identifier", "invalid SQL identifier: %s")
          ,Map.entry("jdbc_statement_closed", "statement is closed")
          ,Map.entry("jdbc_param_not_set", "parameter %d not set")
          ,Map.entry("jdbc_batch_failed", "batch command %d failed: %s")
          ,Map.entry("jdbc_batch_query_refused", "a query that returns rows is not allowed in a batch")
          ,Map.entry("jdbc_batch_sql_on_prepared", "addBatch(String) is not valid on a PreparedStatement; set the parameters and call addBatch()")
          ,Map.entry("jdbc_feature_unsupported", "feature not supported by the AxonBase JDBC driver: %s")
          ,Map.entry("jdbc_param_invalid_index", "invalid parameter index: %d")
          ,Map.entry("jdbc_parent_logger_unsupported", "getParentLogger is not supported")
          ,Map.entry("sdk_connect_failed", "failed to connect to %s: %s: %s")
          ,Map.entry("sdk_certificate_begin_response_invalid", "invalid certificate.begin response")
          ,Map.entry("sdk_certificate_complete_response_invalid", "invalid certificate.complete response")
          ,Map.entry("sdk_websocket_closed", "WebSocket connection is not open")
          ,Map.entry("sdk_send_failed", "failed to send %s")
          ,Map.entry("sdk_call_timeout", "call timed out: %s")
          ,Map.entry("sdk_call_interrupted", "call interrupted")
          ,Map.entry("sdk_call_execution_failed", "call execution failed: %s")
          ,Map.entry("sdk_rpc_response_invalid", "RPC response is not an object")
          ,Map.entry("sdk_server_error", "server error: %s")
          ,Map.entry("sdk_saga_already_begun", "SAGA already begun: %s")
          ,Map.entry("sdk_saga_begin_failed", "failed to begin SAGA: %s")
          ,Map.entry("sdk_saga_not_begun", "SAGA not begun")
          ,Map.entry("sdk_saga_already_finished", "SAGA already finished")
          ,Map.entry("sdk_saga_commit_failed", "SAGA commit failed: %s")
          ,Map.entry("sdk_transaction_already_begun", "transaction already begun: %s")
          ,Map.entry("sdk_transaction_not_begun", "transaction not begun")
          ,Map.entry("sdk_transaction_already_finished", "transaction already finished")
          ,Map.entry("sdk_axon_required", "axon must not be null")
          ,Map.entry("sdk_correlation_id_required", "correlationId must not be null")
          ,Map.entry("sdk_migration_directory_not_found", "migration directory not found: %s")
          ,Map.entry("sdk_migration_read_failed", "failed to read migration: %s")
          ,Map.entry("sdk_migration_checksum_changed", "migration checksum changed: %s")
          ,Map.entry("sdk_migration_duplicate_version", "duplicate migration version: %s")
          ,Map.entry("spring_saga_scope_required", "sagaScope must not be null")
          ,Map.entry("spring_transaction_manager_required", "transactionManager must not be null")
          ,Map.entry("spring_work_required", "work must not be null")
          ,Map.entry("spring_saga_name_required", "sagaName must not be blank")
          ,Map.entry("spring_correlation_id_blank", "correlationId must not be blank")
          ,Map.entry("spring_no_active_saga", "no active SAGA for correlation: %s")
          ,Map.entry("spring_datasource_required", "dataSource must not be null")
          ,Map.entry("spring_join_saga_failed", "failed to join saga for correlation: %s")
          ,Map.entry("spring_ws_insecure_url", "insecure URL: use wss:// for authenticated connections")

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
