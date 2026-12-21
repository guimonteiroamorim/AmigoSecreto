package br.unitins.amigosecreto.scheduler;

import br.unitins.amigosecreto.service.LembreteService;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

@ApplicationScoped
public class LembreteAgendadoScheduler {

    private static final Logger LOG = Logger.getLogger(LembreteAgendadoScheduler.class);

    @Inject
    LembreteService lembreteService;

    @Scheduled(
        every = "${app.scheduler.lembretes.every:15m}",
        concurrentExecution = Scheduled.ConcurrentExecution.SKIP
    )
    public void executarLembretes() {
        try {
            lembreteService.processarLembretesAgendados();
        } catch (Exception ex) {
            LOG.error("Erro ao processar job agendado de lembretes.", ex);
        }
    }
}
