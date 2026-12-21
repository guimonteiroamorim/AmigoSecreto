package br.unitins.amigosecreto.model.converterjpa;

import br.unitins.amigosecreto.model.TipoLembrete;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class TipoLembreteConverter implements AttributeConverter<TipoLembrete, String> {

    @Override
    public String convertToDatabaseColumn(TipoLembrete attribute) {
        return attribute == null ? null : attribute.name();
    }

    @Override
    public TipoLembrete convertToEntityAttribute(String dbData) {
        return dbData == null ? null : TipoLembrete.valueOf(dbData);
    }
}
