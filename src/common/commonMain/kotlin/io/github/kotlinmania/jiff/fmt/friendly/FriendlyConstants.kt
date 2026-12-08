package io.github.kotlinmania.jiff.fmt.friendly

import io.github.kotlinmania.jiff.fmt.friendly.parser.SpanParser
import io.github.kotlinmania.jiff.fmt.friendly.printer.SpanPrinter

/**
 * The default span/duration parser that we use.
 */
public var DEFAULT_SPAN_PARSER: SpanParser = SpanParser.new()

/**
 * The default span/duration printer that we use.
 */
public var DEFAULT_SPAN_PRINTER: SpanPrinter = SpanPrinter.new()
