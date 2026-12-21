package br.unitins.amigosecreto.exception;

import io.quarkus.security.ForbiddenException;
import io.quarkus.security.UnauthorizedException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

@ApplicationScoped
public class TratadorDeErros {

    private static final Logger LOG = Logger.getLogger(TratadorDeErros.class);
    private static final String PROBLEM_JSON = "application/problem+json";

    @ServerExceptionMapper
    public Response handleNotFound(ResourceNotFoundException ex, UriInfo uriInfo) {
        return build(404, "urn:amigo-secreto:erro:nao-encontrado", "Recurso nao encontrado", ex.getMessage(), uriInfo);
    }

    @ServerExceptionMapper
    public Response handleValidation(ValidationException ex, UriInfo uriInfo) {
        Problem problem = Problem.of(
            "urn:amigo-secreto:erro:validacao",
            "Dados invalidos",
            400,
            ex.getMessage(),
            instancePath(uriInfo),
            ex.getFieldErrors()
        );
        return Response.status(400).type(PROBLEM_JSON).entity(problem).build();
    }

    @ServerExceptionMapper
    public Response handleConstraintViolation(ConstraintViolationException ex, UriInfo uriInfo) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            String path = violation.getPropertyPath() != null ? violation.getPropertyPath().toString() : "campo";
            int lastDot = path.lastIndexOf('.');
            String fieldName = lastDot >= 0 ? path.substring(lastDot + 1) : path;
            errors.putIfAbsent(fieldName, violation.getMessage());
        }
        Problem problem = Problem.of(
            "urn:amigo-secreto:erro:validacao",
            "Dados invalidos",
            400,
            "Um ou mais campos enviados sao invalidos.",
            instancePath(uriInfo),
            errors
        );
        return Response.status(400).type(PROBLEM_JSON).entity(problem).build();
    }

    @ServerExceptionMapper
    public Response handleBusinessRule(BusinessRuleException ex, UriInfo uriInfo) {
        return build(409, "urn:amigo-secreto:erro:conflito-negocio", "Regra de negocio", ex.getMessage(), uriInfo);
    }

    @ServerExceptionMapper
    public Response handleForbiddenOperation(ForbiddenOperationException ex, UriInfo uriInfo) {
        return build(403, "urn:amigo-secreto:erro:acesso-negado", "Acesso negado", ex.getMessage(), uriInfo);
    }

    @ServerExceptionMapper
    public Response handleQuarkusForbidden(ForbiddenException ex, UriInfo uriInfo) {
        return build(
            403,
            "urn:amigo-secreto:erro:acesso-negado",
            "Acesso negado",
            "Voce nao possui permissao para executar esta operacao.",
            uriInfo
        );
    }

    @ServerExceptionMapper
    public Response handleUnauthorizedOperation(UnauthorizedOperationException ex, UriInfo uriInfo) {
        return build(401, "urn:amigo-secreto:erro:nao-autenticado", "Nao autenticado", ex.getMessage(), uriInfo);
    }

    @ServerExceptionMapper
    public Response handleQuarkusUnauthorized(UnauthorizedException ex, UriInfo uriInfo) {
        return build(
            401,
            "urn:amigo-secreto:erro:nao-autenticado",
            "Nao autenticado",
            "Autenticacao obrigatoria para acessar este recurso.",
            uriInfo
        );
    }

    @ServerExceptionMapper
    public Response handleUnsupportedMedia(UnsupportedMediaException ex, UriInfo uriInfo) {
        return build(415, "urn:amigo-secreto:erro:midia-nao-suportada", "Tipo de arquivo nao suportado", ex.getMessage(), uriInfo);
    }

    @ServerExceptionMapper
    public Response handleRateLimit(LoginRateLimitException ex, UriInfo uriInfo) {
        Problem problem = Problem.of(
            "urn:amigo-secreto:erro:muitas-requisicoes",
            "Muitas requisicoes",
            429,
            ex.getMessage(),
            instancePath(uriInfo)
        );
        return Response.status(429)
            .type(PROBLEM_JSON)
            .header("Retry-After", String.valueOf(ex.getRetryAfterSeconds()))
            .entity(problem)
            .build();
    }

    @ServerExceptionMapper
    public Response handleKeycloakIntegration(KeycloakIntegrationException ex, UriInfo uriInfo) {
        LOG.error("Falha na integracao com o provedor de identidade", ex);
        return build(
            503,
            "urn:amigo-secreto:erro:servico-identidade-indisponivel",
            "Servico de autenticacao indisponivel",
            "Nao foi possivel concluir a operacao de identidade no momento. Tente novamente em instantes.",
            uriInfo
        );
    }

    @ServerExceptionMapper
    public Response handleStorageUnavailable(ArmazenamentoIndisponivelException ex, UriInfo uriInfo) {
        LOG.error("Falha na integracao com o armazenamento de arquivos", ex);
        return build(
            503,
            "urn:amigo-secreto:erro:armazenamento-indisponivel",
            "Armazenamento indisponivel",
            "Nao foi possivel acessar o servico de imagens no momento. Tente novamente em instantes.",
            uriInfo
        );
    }

    @ServerExceptionMapper
    public Response handleWebApplication(WebApplicationException ex, UriInfo uriInfo) {
        int status = ex.getResponse() != null ? ex.getResponse().getStatus() : 500;
        String detail = switch (status) {
            case 400 -> "Requisicao malformada.";
            case 401 -> "Autenticacao obrigatoria.";
            case 403 -> "Acesso negado.";
            case 404 -> "Endpoint ou recurso nao encontrado.";
            case 405 -> "Metodo HTTP nao permitido.";
            case 413 -> "Payload excede o limite maximo permitido.";
            case 415 -> "Tipo de conteudo nao suportado.";
            default -> "Nao foi possivel processar a requisicao.";
        };
        if (status >= 500) {
            LOG.error("Erro HTTP interno ao processar requisicao", ex);
        }
        return build(status, "urn:amigo-secreto:erro:http-" + status, "Erro na requisicao", detail, uriInfo);
    }

    @ServerExceptionMapper
    public Response handleUnexpected(Throwable ex, UriInfo uriInfo) {
        LOG.error("Erro interno nao tratado", ex);
        return build(
            500,
            "urn:amigo-secreto:erro:interno",
            "Erro interno do servidor",
            "Ocorreu um erro interno inesperado.",
            uriInfo
        );
    }

    private Response build(int status, String type, String title, String detail, UriInfo uriInfo) {
        Problem problem = Problem.of(type, title, status, detail, instancePath(uriInfo));
        return Response.status(status).type(PROBLEM_JSON).entity(problem).build();
    }

    private String instancePath(UriInfo uriInfo) {
        return uriInfo != null ? uriInfo.getPath() : "";
    }
}
