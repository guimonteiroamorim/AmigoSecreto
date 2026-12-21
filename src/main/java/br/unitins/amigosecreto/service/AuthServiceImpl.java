package br.unitins.amigosecreto.service;

import br.unitins.amigosecreto.dto.AtualizarTelefoneRequestDTO;
import br.unitins.amigosecreto.dto.AuthConfigResponseDTO;
import br.unitins.amigosecreto.dto.EsqueciSenhaRequestDTO;
import br.unitins.amigosecreto.dto.LoginRequestDTO;
import br.unitins.amigosecreto.dto.RedefinirSenhaRequestDTO;
import br.unitins.amigosecreto.dto.RegisterRequestDTO;
import br.unitins.amigosecreto.dto.UsuarioMeResponseDTO;
import br.unitins.amigosecreto.exception.ConflictException;
import br.unitins.amigosecreto.exception.ForbiddenOperationException;
import br.unitins.amigosecreto.exception.UnauthorizedOperationException;
import br.unitins.amigosecreto.exception.ValidationException;
import br.unitins.amigosecreto.model.ConviteEmail;
import br.unitins.amigosecreto.model.PapelUsuario;
import br.unitins.amigosecreto.model.Portfolio;
import br.unitins.amigosecreto.model.StatusConvite;
import br.unitins.amigosecreto.model.TipoTokenAcao;
import br.unitins.amigosecreto.model.TipoTutorial;
import br.unitins.amigosecreto.model.TokenAcaoConta;
import br.unitins.amigosecreto.model.Usuario;
import br.unitins.amigosecreto.repository.ConviteEmailRepository;
import br.unitins.amigosecreto.repository.PortfolioRepository;
import br.unitins.amigosecreto.repository.TokenAcaoContaRepository;
import br.unitins.amigosecreto.repository.UsuarioRepository;
import br.unitins.amigosecreto.security.BffSession;
import br.unitins.amigosecreto.security.BffSessionStore;
import br.unitins.amigosecreto.security.GoogleClaims;
import br.unitins.amigosecreto.security.GoogleOAuthGateway;
import br.unitins.amigosecreto.security.GoogleOAuthStateStore;
import br.unitins.amigosecreto.security.KeycloakAuthGateway;
import br.unitins.amigosecreto.security.KeycloakClaims;
import br.unitins.amigosecreto.security.KeycloakTokenResult;
import br.unitins.amigosecreto.security.TokenHashUtil;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
public class AuthServiceImpl implements AuthService {

    @Inject
    UsuarioRepository usuarioRepository;

    @Inject
    PortfolioRepository portfolioRepository;

    @Inject
    ConviteEmailRepository conviteEmailRepository;

    @Inject
    TokenAcaoContaRepository tokenAcaoContaRepository;

    @Inject
    KeycloakAuthGateway keycloakAuthGateway;

    @Inject
    BffSessionStore sessionStore;

    @Inject
    GoogleOAuthGateway googleOAuthGateway;

    @Inject
    GoogleOAuthStateStore googleOAuthStateStore;

    @Inject
    EmailNotificacaoService emailNotificacaoService;

    @ConfigProperty(name = "app.frontend.url", defaultValue = "http://localhost:4200")
    String frontendUrl;

    @ConfigProperty(name = "app.security.reset-token-minutes", defaultValue = "45")
    long resetTokenMinutes;

    @Override
    public AuthConfigResponseDTO obterConfiguracaoPublica() {
        return new AuthConfigResponseDTO(googleOAuthGateway.isConfigurado());
    }

    @Override
    public InicioGoogleOAuth iniciarLoginGoogle() {
        if (!googleOAuthGateway.isConfigurado()) {
            throw new ConflictException("Login com Google nao esta configurado neste ambiente.");
        }
        GoogleOAuthStateStore.GeneratedState generated = googleOAuthStateStore.gerar();
        String url = googleOAuthGateway.construirUrlAutorizacao(generated.state());
        return new InicioGoogleOAuth(url, generated.cookieHash());
    }

    @Override
    public ResultadoLogin autenticarComGoogle(String code, String state, String stateCookieHash) {
        if (!googleOAuthGateway.isConfigurado()) {
            throw new ConflictException("Login com Google nao esta configurado neste ambiente.");
        }
        if (!googleOAuthStateStore.consumirEValidar(state, stateCookieHash)) {
            throw new ForbiddenOperationException("Solicitacao de login com Google invalida ou expirada. Tente novamente.");
        }

        GoogleClaims claims = googleOAuthGateway.trocarCodigoEValidarIdToken(code);
        if (claims == null || !claims.emailVerified()) {
            throw new ForbiddenOperationException("Seu e-mail do Google precisa estar verificado para entrar.");
        }
        if (claims.sub() == null || claims.sub().isBlank() || claims.email() == null || claims.email().isBlank()) {
            throw new UnauthorizedOperationException("Dados de identidade do Google incompletos.");
        }

        String googleSub = claims.sub().trim();
        String emailNormalizado = claims.email().trim().toLowerCase(Locale.ROOT);
        String nomeSeguro = (claims.nomeCompleto() != null && !claims.nomeCompleto().isBlank())
            ? claims.nomeCompleto().trim()
            : emailNormalizado;
        if (nomeSeguro.length() > 120) {
            nomeSeguro = nomeSeguro.substring(0, 120);
        }

        record UsuarioGoogleResolvido(Usuario usuario, Portfolio portfolio, Set<String> rolesEfetivas) {}

        // 1. Tenta localizar por google_sub ou vincular conta existente com email verificado
        UsuarioGoogleResolvido existente = QuarkusTransaction.requiringNew().call(() -> {
            Optional<Usuario> porSub = usuarioRepository.findByGoogleSub(googleSub);
            Usuario usuario;
            if (porSub.isPresent()) {
                usuario = porSub.get();
                if (!usuario.isAtivo() || usuario.isContaTeste()) {
                    throw new ForbiddenOperationException("Esta conta esta desativada. Procure o organizador da familia.");
                }
            } else {
                Optional<Usuario> porEmail = usuarioRepository.findByEmailIgnoreCase(emailNormalizado);
                if (porEmail.isEmpty()) {
                    return null;
                }
                usuario = porEmail.get();
                if (!usuario.isAtivo() || usuario.isContaTeste()) {
                    throw new ForbiddenOperationException("Esta conta esta desativada. Procure o organizador da familia.");
                }
                if (usuario.getGoogleSub() != null && !usuario.getGoogleSub().equals(googleSub)) {
                    throw new ConflictException("Este e-mail ja esta vinculado a outra conta Google.");
                }
                // Vinculo seguro garantido porque email_verified == true foi validado no id_token
                usuario.setGoogleSub(googleSub);
            }

            Portfolio portfolio = portfolioRepository.findByUsuarioId(usuario.getId()).orElseGet(() -> {
                Portfolio novo = criarPortfolioInicial(usuario);
                portfolioRepository.persist(novo);
                return novo;
            });

            // Papel sempre derivado do banco/Keycloak (nunca do cliente ou do Google)
            Set<String> roles = usuario.getPapel() == PapelUsuario.ADMIN
                ? Set.of(PapelUsuario.ADMIN.name(), PapelUsuario.PARTICIPANTE.name())
                : Set.of(PapelUsuario.PARTICIPANTE.name());
            return new UsuarioGoogleResolvido(usuario, portfolio, roles);
        });

        UsuarioGoogleResolvido resolvido = existente;
        if (resolvido == null) {
            // 2. Usuario novo: cria no Keycloak como PARTICIPANTE com senha aleatoria forte (nunca exposta)
            String senhaAleatoriaForte = TokenHashUtil.gerarTokenSeguro256Bits() + "Aa1!";
            String keycloakId = keycloakAuthGateway.criarUsuarioParticipante(nomeSeguro, emailNormalizado, senhaAleatoriaForte);
            String nomeFinal = nomeSeguro;
            try {
                resolvido = QuarkusTransaction.requiringNew().call(() -> {
                    Usuario novo = new Usuario();
                    novo.setKeycloakId(keycloakId);
                    novo.setGoogleSub(googleSub);
                    novo.setNomeCompleto(nomeFinal);
                    novo.setEmail(emailNormalizado);
                    novo.setPapel(PapelUsuario.PARTICIPANTE);
                    novo.setPossuiSenhaLocal(false);
                    usuarioRepository.persist(novo);

                    Portfolio portfolio = criarPortfolioInicial(novo);
                    portfolioRepository.persist(portfolio);

                    List<ConviteEmail> pendentes = conviteEmailRepository.listarPendentesPorEmail(emailNormalizado);
                    for (ConviteEmail convite : pendentes) {
                        convite.setStatus(StatusConvite.CADASTRADO);
                    }

                    return new UsuarioGoogleResolvido(novo, portfolio, Set.of(PapelUsuario.PARTICIPANTE.name()));
                });
            } catch (RuntimeException ex) {
                // Rollback compensatorio no Keycloak caso o PostgreSQL falhe
                keycloakAuthGateway.excluirUsuario(keycloakId);
                throw ex;
            }
        }

        // 3. Cria sessao BFF HttpOnly compativel com BffCookieAuthenticationMechanism e invalidacao imediata
        BffSession session = sessionStore.criarSessao(
            resolvido.usuario().getId(),
            resolvido.usuario().getKeycloakId(),
            resolvido.usuario().getEmail(),
            resolvido.rolesEfetivas(),
            null,
            null,
            null
        );

        return new ResultadoLogin(
            session,
            UsuarioMeResponseDTO.valueOf(resolvido.usuario(), resolvido.portfolio())
        );
    }

    @Override
    public UsuarioMeResponseDTO registrar(RegisterRequestDTO dto) {
        String emailNormalizado = dto.email().trim().toLowerCase(Locale.ROOT);
        String nomeLimpo = dto.nomeCompleto().trim();
        String telefoneE164 = TelefoneUtil.normalizarObrigatorio(dto.telefone());

        boolean jaExiste = QuarkusTransaction.requiringNew().call(
            () -> usuarioRepository.findByEmailIgnoreCase(emailNormalizado).isPresent()
        );
        if (jaExiste) {
            throw new ConflictException("Ja existe uma conta cadastrada com este e-mail.");
        }

        String keycloakId = keycloakAuthGateway.criarUsuarioParticipante(nomeLimpo, emailNormalizado, dto.senha());

        try {
            return QuarkusTransaction.requiringNew().call(() -> {
                Usuario usuario = new Usuario();
                usuario.setKeycloakId(keycloakId);
                usuario.setNomeCompleto(nomeLimpo);
                usuario.setEmail(emailNormalizado);
                usuario.setTelefone(telefoneE164);
                usuario.setPapel(PapelUsuario.PARTICIPANTE);
                usuarioRepository.persist(usuario);

                Portfolio portfolio = criarPortfolioInicial(usuario);
                portfolioRepository.persist(portfolio);

                List<ConviteEmail> pendentes = conviteEmailRepository.listarPendentesPorEmail(emailNormalizado);
                for (ConviteEmail convite : pendentes) {
                    convite.setStatus(StatusConvite.CADASTRADO);
                }

                return UsuarioMeResponseDTO.valueOf(usuario, portfolio);
            });
        } catch (RuntimeException ex) {
            // Rollback compensatorio no Keycloak para evitar conta orfa caso o PostgreSQL falhe
            keycloakAuthGateway.excluirUsuario(keycloakId);
            throw ex;
        }
    }

    @Override
    public ResultadoLogin autenticar(LoginRequestDTO dto) {
        KeycloakTokenResult tokenResult = keycloakAuthGateway.loginComSenha(dto.email(), dto.senha());
        KeycloakClaims claims = tokenResult.claims();

        record UsuarioSincronizado(Usuario usuario, Portfolio portfolio, Set<String> rolesEfetivas) {}

        UsuarioSincronizado sincronizado = QuarkusTransaction.requiringNew().call(() -> {
            PapelUsuario papelDoKeycloak = claims.roles().contains(PapelUsuario.ADMIN.name())
                ? PapelUsuario.ADMIN
                : PapelUsuario.PARTICIPANTE;

            Optional<Usuario> existenteOpt = usuarioRepository.findByKeycloakId(claims.subject());
            Usuario usuario;
            Portfolio portfolio;

            if (existenteOpt.isPresent()) {
                usuario = existenteOpt.get();
                if (!usuario.isAtivo() || usuario.isContaTeste()) {
                    throw new UnauthorizedOperationException("E-mail ou senha invalidos.");
                }
                // Papel sempre derivado do Keycloak (impede auto-promocao a ADMIN)
                usuario.setPapel(papelDoKeycloak);
                if (claims.email() != null && !claims.email().isBlank()) {
                    usuario.setEmail(claims.email().trim().toLowerCase(Locale.ROOT));
                }
                portfolio = portfolioRepository.findByUsuarioId(usuario.getId()).orElseGet(() -> {
                    Portfolio novo = criarPortfolioInicial(usuario);
                    portfolioRepository.persist(novo);
                    return novo;
                });
            } else {
                // Sincronizacao segura (ex.: usuario ADMIN inicial importado no realm)
                usuario = new Usuario();
                usuario.setKeycloakId(claims.subject());
                usuario.setEmail(claims.email() != null && !claims.email().isBlank()
                    ? claims.email().trim().toLowerCase(Locale.ROOT)
                    : dto.email().trim().toLowerCase(Locale.ROOT));
                usuario.setNomeCompleto(claims.nomeCompleto() != null && !claims.nomeCompleto().isBlank()
                    ? claims.nomeCompleto().trim()
                    : usuario.getEmail());
                usuario.setPapel(papelDoKeycloak);
                usuarioRepository.persist(usuario);

                portfolio = criarPortfolioInicial(usuario);
                portfolioRepository.persist(portfolio);

                List<ConviteEmail> pendentes = conviteEmailRepository.listarPendentesPorEmail(usuario.getEmail());
                for (ConviteEmail convite : pendentes) {
                    convite.setStatus(StatusConvite.CADASTRADO);
                }
            }

            Set<String> roles = papelDoKeycloak == PapelUsuario.ADMIN
                ? Set.of(PapelUsuario.ADMIN.name(), PapelUsuario.PARTICIPANTE.name())
                : Set.of(PapelUsuario.PARTICIPANTE.name());

            return new UsuarioSincronizado(usuario, portfolio, roles);
        });

        BffSession session = sessionStore.criarSessao(
            sincronizado.usuario().getId(),
            sincronizado.usuario().getKeycloakId(),
            sincronizado.usuario().getEmail(),
            sincronizado.rolesEfetivas(),
            tokenResult.accessToken(),
            tokenResult.refreshToken(),
            tokenResult.accessTokenExpiresAt()
        );

        return new ResultadoLogin(
            session,
            UsuarioMeResponseDTO.valueOf(sincronizado.usuario(), sincronizado.portfolio())
        );
    }

    @Override
    public void logout(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        Optional<BffSession> removida = sessionStore.invalidar(sessionId);
        removida.ifPresent(s -> keycloakAuthGateway.encerrarSessao(s.refreshToken()));
    }

    @Override
    @Transactional
    public UsuarioMeResponseDTO buscarPerfilAtual(Usuario usuario) {
        Usuario gerenciado = usuarioRepository.findAtivoById(usuario.getId())
            .orElseThrow(() -> new UnauthorizedOperationException("Conta inativa ou nao encontrada."));
        Portfolio portfolio = portfolioRepository.findByUsuarioId(gerenciado.getId()).orElse(null);
        return UsuarioMeResponseDTO.valueOf(gerenciado, portfolio);
    }

    @Override
    @Transactional
    public UsuarioMeResponseDTO atualizarMeuTelefone(Usuario usuario, AtualizarTelefoneRequestDTO dto) {
        String telefoneE164 = TelefoneUtil.normalizarObrigatorio(dto.telefone());
        Usuario gerenciado = usuarioRepository.findAtivoById(usuario.getId())
            .orElseThrow(() -> new UnauthorizedOperationException("Conta inativa ou nao encontrada."));
        gerenciado.setTelefone(telefoneE164);
        Portfolio portfolio = portfolioRepository.findByUsuarioId(gerenciado.getId()).orElse(null);
        return UsuarioMeResponseDTO.valueOf(gerenciado, portfolio);
    }

    @Override
    @Transactional
    public UsuarioMeResponseDTO concluirTutorial(Usuario usuario, TipoTutorial tipo) {
        Usuario gerenciado = usuarioRepository.findAtivoById(usuario.getId())
            .orElseThrow(() -> new UnauthorizedOperationException("Conta inativa ou nao encontrada."));
        if (tipo == TipoTutorial.ADMIN && gerenciado.getPapel() != PapelUsuario.ADMIN) {
            throw new ForbiddenOperationException("Apenas administradores podem concluir o tutorial de administrador.");
        }
        OffsetDateTime agora = OffsetDateTime.now(ZoneOffset.UTC);
        if (tipo == TipoTutorial.PARTICIPANTE && gerenciado.getTutorialParticipanteConcluidoEm() == null) {
            gerenciado.setTutorialParticipanteConcluidoEm(agora);
        } else if (tipo == TipoTutorial.ADMIN && gerenciado.getTutorialAdminConcluidoEm() == null) {
            gerenciado.setTutorialAdminConcluidoEm(agora);
        }
        Portfolio portfolio = portfolioRepository.findByUsuarioId(gerenciado.getId()).orElse(null);
        return UsuarioMeResponseDTO.valueOf(gerenciado, portfolio);
    }

    @Override
    @Transactional
    public UsuarioMeResponseDTO resetarTutorial(Usuario usuario, TipoTutorial tipo) {
        Usuario gerenciado = usuarioRepository.findAtivoById(usuario.getId())
            .orElseThrow(() -> new UnauthorizedOperationException("Conta inativa ou nao encontrada."));
        if (tipo == TipoTutorial.ADMIN && gerenciado.getPapel() != PapelUsuario.ADMIN) {
            throw new ForbiddenOperationException("Apenas administradores podem reiniciar o tutorial de administrador.");
        }
        if (tipo == TipoTutorial.PARTICIPANTE) {
            gerenciado.setTutorialParticipanteConcluidoEm(null);
        } else if (tipo == TipoTutorial.ADMIN) {
            gerenciado.setTutorialAdminConcluidoEm(null);
        }
        Portfolio portfolio = portfolioRepository.findByUsuarioId(gerenciado.getId()).orElse(null);
        return UsuarioMeResponseDTO.valueOf(gerenciado, portfolio);
    }

    @Override
    public void solicitarRedefinicaoSenha(EsqueciSenhaRequestDTO dto) {
        String emailNormalizado = dto.email().trim().toLowerCase(Locale.ROOT);

        record DadosEnvioReset(String email, String nomeCompleto, String rawToken) {}

        Optional<DadosEnvioReset> dadosOpt = QuarkusTransaction.requiringNew().call(() -> {
            Optional<Usuario> usuarioOpt = usuarioRepository.findByEmailIgnoreCase(emailNormalizado)
                .filter(Usuario::isAtivo);
            if (usuarioOpt.isEmpty()) {
                return Optional.empty();
            }
            Usuario usuario = usuarioOpt.get();
            OffsetDateTime agora = OffsetDateTime.now(ZoneOffset.UTC);

            tokenAcaoContaRepository.invalidarPendentesDoUsuario(usuario.getId(), TipoTokenAcao.REDEFINICAO_SENHA, agora);

            String rawToken = TokenHashUtil.gerarTokenSeguro256Bits();
            String tokenHash = TokenHashUtil.sha256Hex(rawToken);

            TokenAcaoConta acao = new TokenAcaoConta();
            acao.setUsuario(usuario);
            acao.setTipo(TipoTokenAcao.REDEFINICAO_SENHA);
            acao.setTokenHash(tokenHash);
            acao.setExpiraEm(agora.plusMinutes(Math.max(15L, resetTokenMinutes)));
            tokenAcaoContaRepository.persist(acao);

            return Optional.of(new DadosEnvioReset(usuario.getEmail(), usuario.getNomeCompleto(), rawToken));
        });

        // Envio fora da transacao apontando exclusivamente para a tela do Angular (nunca execute-actions-email)
        dadosOpt.ifPresent(dados -> {
            String base = frontendUrl.endsWith("/") ? frontendUrl.substring(0, frontendUrl.length() - 1) : frontendUrl;
            String link = base + "/redefinir-senha?token=" + URLEncoder.encode(dados.rawToken(), StandardCharsets.UTF_8);
            emailNotificacaoService.enviarRedefinicaoSenha(dados.email(), dados.nomeCompleto(), link);
        });
    }

    @Override
    @Transactional
    public void redefinirSenha(RedefinirSenhaRequestDTO dto) {
        if (dto.novaSenha() == null || dto.novaSenha().length() < 8) {
            throw new ValidationException("novaSenha", "A nova senha deve ter no minimo 8 caracteres.");
        }
        String tokenHash = TokenHashUtil.sha256Hex(dto.token().trim());
        OffsetDateTime agora = OffsetDateTime.now(ZoneOffset.UTC);

        // Consumo atomico garante uso unico mesmo sob requisicoes concorrentes simultaneas
        int consumidos = tokenAcaoContaRepository.consumirAtomicamente(tokenHash, TipoTokenAcao.REDEFINICAO_SENHA, agora);
        if (consumidos != 1) {
            throw new ValidationException("token", "Token de redefinicao invalido, expirado ou ja utilizado.");
        }

        TokenAcaoConta token = tokenAcaoContaRepository.findByTokenHash(tokenHash)
            .orElseThrow(() -> new ValidationException("token", "Token de redefinicao invalido."));

        Usuario usuario = token.getUsuario();
        if (!usuario.isAtivo()) {
            throw new ValidationException("token", "Conta inativa. Entre em contato com o organizador.");
        }

        keycloakAuthGateway.redefinirSenha(usuario.getKeycloakId(), dto.novaSenha());
        usuario.setPossuiSenhaLocal(true);
        sessionStore.invalidarPorUsuarioId(usuario.getId());
    }

    private Portfolio criarPortfolioInicial(Usuario usuario) {
        Portfolio portfolio = new Portfolio();
        portfolio.setUsuario(usuario);
        String nome = usuario.getNomeCompleto() != null ? usuario.getNomeCompleto().trim() : "Familiar";
        portfolio.setNomeExibicao(nome.length() > 80 ? nome.substring(0, 80) : nome);
        return portfolio;
    }
}
