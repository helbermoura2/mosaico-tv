package br.com.mosaicotv.cobalt;

import androidx.core.content.FileProvider;

/**
 * Provedor de arquivos do Cobalt com classe própria: o host (TV e mobile)
 * já declara androidx.core.content.FileProvider para atualizações, e o
 * manifest merger não aceita dois provedores com a mesma classe e
 * authorities diferentes.
 */
public class CobaltFileProvider extends FileProvider {
}
