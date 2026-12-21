package br.unitins.amigosecreto.model.converterjpa;

import br.unitins.amigosecreto.model.StatusEnvioLembrete;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class StatusEnvioLembreteConverter implements AttributeConverter<StatusEnvioLembrete, String> {

    @Override
    public String convertToDatabaseColumn(StatusEnvioLembrete attribute) {
        return attribute == null ? null : attribute.name();
    }

    @Override
    public StatusEnvioLembrete convertToEntityAttribute(String dbData) {
        return dbData == null ? null : StatusEnvioLembrete.valueOf(dbData);
    }
}
