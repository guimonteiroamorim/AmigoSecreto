package br.unitins.amigosecreto.scheduler;

import br.unitins.amigosecreto.model.Sala;
import br.unitins.amigosecreto.repository.SalaRepository;
import br.unitins.amigosecreto.service.LembreteService;
import br.unitins.amigosecreto.service.SorteioService;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.jboss.logging.Logger;

@ApplicationScoped
public class SorteioAgendadoScheduler {

    private static final Logger LOG = Logger.getLogger(SorteioAgendadoScheduler.class);

    @Inject
    SalaRepository salaRepository;

    @Inject
    SorteioService sorteioService;

    @Inject
    LembreteService lembreteService;

    @Scheduled(
        every = "${app.scheduler.sorteio.every:60s}",
        concurrentExecution = Scheduled.ConcurrentExecution.SKIP
    )
    public void verificarSalasVencidas() {
        OffsetDateTime agora = OffsetDateTime.now(ZoneOffset.UTC);
        List<Long> salaIds = QuarkusTransaction.requiringNew().call(() ->
            salaRepository.listarAbertasComPrazoVencido(agora).stream()
                .map(Sala::getId)
                .toList()
        );

        for (Long salaId : salaIds) {
            try {
                SorteioService.StatusExecucaoAgendada status = sorteioService.executarSeVencido(salaId);
                if (status.resultado() == SorteioService.ResultadoExecucaoAgendada.EXECUTADO) {
                    LOG.infof("Sorteio automatico executado com sucesso para a sala %d (%d participantes).", salaId, status.confirmados());
                } else if (status.resultado() == SorteioService.ResultadoExecucaoAgendada.MINIMO_NAO_ATINGIDO) {
                    LOG.warnf("Sala %d atingiu o prazo sem minimo de participantes (%d confirmados).", salaId, status.confirmados());
                    lembreteService.notificarAdminMinimoInsuficiente(salaId, status.confirmados());
                }
            } catch (Exception ex) {
                LOG.errorf(ex, "Erro ao processar sorteio automatico da sala %d.", salaId);
            }
        }
    }
}
