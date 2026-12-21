package br.unitins.amigosecreto.model.converterjpa;

import br.unitins.amigosecreto.model.TipoTokenAcao;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class TipoTokenAcaoConverter implements AttributeConverter<TipoTokenAcao, String> {

    @Override
    public String convertToDatabaseColumn(TipoTokenAcao attribute) {
        return attribute == null ? null : attribute.name();
    }

    @Override
    public TipoTokenAcao convertToEntityAttribute(String dbData) {
        return dbData == null ? null : TipoTokenAcao.valueOf(dbData);
    }
}
