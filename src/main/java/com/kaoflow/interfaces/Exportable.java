package com.kaoflow.interfaces;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * Implemented by exporters that can write data to files.
 */
public interface Exportable<T> {

    Path exportToCsv(List<T> data, Path outputPath) throws IOException;

    Path exportToPdf(List<T> data, Path outputPath) throws IOException;

    String getExportDescription();
}
